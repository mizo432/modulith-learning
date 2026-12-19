package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位スコア（INF-PR-02）の単体テスト（UC-PR-004 価値を評価する）。
 *
 * <p>価値スコアは {@link PriorityScore#VALUE_SCORE_MIN}〜{@link PriorityScore#VALUE_SCORE_MAX} の整数（UC 制約1、代替フロー3a）。
 * 1 つの要求項目（バックログアイテム）に優先順位スコアは 1 つだけで（INF-PR-02 単一性）、評価し直すと同じスコアを更新する
 * （BUC-PR-02 アクティビティ6）。評価した担当者と日時を記録する（BUC-PR-02 制約2）。状態は評価中（EVALUATING）だけを持ち、未評価は
 * スコアがないことで表す（docs/plans/issue-1019-plan.md M5）。範囲は定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("優先順位スコアの単体テスト（UC-PR-004、INF-PR-02）")
class PriorityScoreTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SCORE_ID = SnowflakeId.of(9101L);
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId FIRST_EVALUATOR = SnowflakeId.of(8001L);
  private static final SnowflakeId SECOND_EVALUATOR = SnowflakeId.of(8002L);
  private static final LocalDateTime FIRST_AT = LocalDateTime.of(2026, 12, 20, 10, 30);
  private static final LocalDateTime SECOND_AT = LocalDateTime.of(2026, 12, 21, 15, 45);
  // 計算者は評価者と取り違えを検出できるよう別の値にする（UC-PR-008）
  private static final SnowflakeId CALCULATOR = SnowflakeId.of(8009L);
  private static final LocalDateTime AT_WITH_NANOS =
      LocalDateTime.of(2026, 12, 22, 9, 15, 30, 123_456_789);
  private static final LocalDateTime AT_TRUNCATED = AT_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
  private static final LocalDateTime THIRD_AT = LocalDateTime.of(2026, 12, 23, 11, 0);
  private static final BigDecimal SCORE_MIN = new BigDecimal(PriorityScore.CALCULATED_SCORE_MIN);
  private static final BigDecimal SCORE_MAX = new BigDecimal(PriorityScore.CALCULATED_SCORE_MAX);

  private static PriorityScore evaluated(int valueScore) {
    return PriorityScore.evaluate(SCORE_ID, BACKLOG_ITEM_ID, valueScore, FIRST_EVALUATOR, FIRST_AT);
  }

  @Test
  @DisplayName("価値スコアの範囲の定数は1〜10（UC-PR-004 制約1）")
  void shouldDefineValueScoreRange() {
    assertThat(PriorityScore.VALUE_SCORE_MIN).isEqualTo(1);
    assertThat(PriorityScore.VALUE_SCORE_MAX).isEqualTo(10);
  }

  @Nested
  @DisplayName("初めての評価（evaluate、基本フロー3〜5）")
  class Evaluate {

    @Test
    @DisplayName("評価したとき、ID・要求項目ID・価値スコア・評価者・評価日時を持ち、状態は評価中（EVALUATING）になる（INF-PR-02 未評価→評価中）")
    void shouldCreateEvaluatingScore() {
      PriorityScore score = evaluated(7);

      assertThat(score.getId()).isEqualTo(SCORE_ID);
      assertThat(score.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(score.getValueScore()).isEqualTo(7);
      assertThat(score.getStatus()).isEqualTo(PriorityScoreStatus.EVALUATING);
      assertThat(score.getEvaluatedBy()).isEqualTo(FIRST_EVALUATOR);
      assertThat(score.getEvaluatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("評価したとき、作成日時と更新日時は評価日時になり、versionは保存前のためnullのまま")
    void shouldSetTimestampsToEvaluatedAt() {
      PriorityScore score = evaluated(7);

      assertThat(score.getCreatedAt()).isEqualTo(FIRST_AT);
      assertThat(score.getUpdatedAt()).isEqualTo(FIRST_AT);
      assertThat(score.getVersion()).isNull();
    }

    @Test
    @DisplayName("価値スコアが下限（VALUE_SCORE_MIN）・上限（VALUE_SCORE_MAX）ちょうどのとき、評価できる（境界値）")
    void shouldAcceptBoundaries() {
      assertThat(evaluated(PriorityScore.VALUE_SCORE_MIN).getValueScore())
          .isEqualTo(PriorityScore.VALUE_SCORE_MIN);
      assertThat(evaluated(PriorityScore.VALUE_SCORE_MAX).getValueScore())
          .isEqualTo(PriorityScore.VALUE_SCORE_MAX);
    }

    @Test
    @DisplayName("価値スコアが下限より1小さい・上限より1大きいとき、IllegalArgumentExceptionとなる（代替フロー3a）")
    void shouldRejectOutOfRange() {
      assertThatThrownBy(() -> evaluated(PriorityScore.VALUE_SCORE_MIN - 1))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> evaluated(PriorityScore.VALUE_SCORE_MAX + 1))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("ID・要求項目ID・評価者・評価日時のいずれかがnullのとき、NullPointerExceptionとなる")
    void shouldRejectNullArguments() {
      assertThatThrownBy(
              () -> PriorityScore.evaluate(null, BACKLOG_ITEM_ID, 7, FIRST_EVALUATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> PriorityScore.evaluate(SCORE_ID, null, 7, FIRST_EVALUATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> PriorityScore.evaluate(SCORE_ID, BACKLOG_ITEM_ID, 7, null, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> PriorityScore.evaluate(SCORE_ID, BACKLOG_ITEM_ID, 7, FIRST_EVALUATOR, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("評価し直し（reevaluate、BUC-PR-02 アクティビティ6・制約2）")
  class Reevaluate {

    @Test
    @DisplayName("評価し直したとき、同じスコア（ID・要求項目ID）のまま価値スコア・評価者・評価日時・更新日時が新しい値になり、作成日時と状態は変わらない")
    void shouldUpdateSameScore() {
      PriorityScore score = evaluated(7);

      score.reevaluate(3, SECOND_EVALUATOR, SECOND_AT);

      assertThat(score.getId()).isEqualTo(SCORE_ID);
      assertThat(score.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(score.getValueScore()).isEqualTo(3);
      assertThat(score.getEvaluatedBy()).isEqualTo(SECOND_EVALUATOR);
      assertThat(score.getEvaluatedAt()).isEqualTo(SECOND_AT);
      assertThat(score.getUpdatedAt()).isEqualTo(SECOND_AT);
      assertThat(score.getCreatedAt()).isEqualTo(FIRST_AT);
      assertThat(score.getStatus()).isEqualTo(PriorityScoreStatus.EVALUATING);
    }

    @Test
    @DisplayName("同じ価値スコアで評価し直したときも、評価者と評価日時を記録し直す（docs/plans/issue-1019-plan.md D9）")
    void shouldRecordEvaluatorEvenWhenValueUnchanged() {
      PriorityScore score = evaluated(7);

      score.reevaluate(7, SECOND_EVALUATOR, SECOND_AT);

      assertThat(score.getValueScore()).isEqualTo(7);
      assertThat(score.getEvaluatedBy()).isEqualTo(SECOND_EVALUATOR);
      assertThat(score.getEvaluatedAt()).isEqualTo(SECOND_AT);
    }

    @Test
    @DisplayName("評価し直しでも下限・上限ちょうどは受け付ける（境界値）")
    void shouldAcceptBoundaries() {
      PriorityScore score = evaluated(7);

      score.reevaluate(PriorityScore.VALUE_SCORE_MIN, SECOND_EVALUATOR, SECOND_AT);
      assertThat(score.getValueScore()).isEqualTo(PriorityScore.VALUE_SCORE_MIN);

      score.reevaluate(PriorityScore.VALUE_SCORE_MAX, SECOND_EVALUATOR, SECOND_AT);
      assertThat(score.getValueScore()).isEqualTo(PriorityScore.VALUE_SCORE_MAX);
    }

    @Test
    @DisplayName("範囲外の価値スコアで評価し直したとき、IllegalArgumentExceptionとなり、価値スコア・評価者・評価日時は元のまま（代替フロー3a）")
    void shouldRejectOutOfRangeWithoutChanging() {
      PriorityScore score = evaluated(7);

      assertThatThrownBy(
              () -> score.reevaluate(PriorityScore.VALUE_SCORE_MIN - 1, SECOND_EVALUATOR, SECOND_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () -> score.reevaluate(PriorityScore.VALUE_SCORE_MAX + 1, SECOND_EVALUATOR, SECOND_AT))
          .isInstanceOf(IllegalArgumentException.class);

      assertThat(score.getValueScore()).isEqualTo(7);
      assertThat(score.getEvaluatedBy()).isEqualTo(FIRST_EVALUATOR);
      assertThat(score.getEvaluatedAt()).isEqualTo(FIRST_AT);
      assertThat(score.getUpdatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("評価者・評価日時がnullのとき、NullPointerExceptionとなる")
    void shouldRejectNullArguments() {
      PriorityScore score = evaluated(7);

      assertThatThrownBy(() -> score.reevaluate(3, null, SECOND_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> score.reevaluate(3, SECOND_EVALUATOR, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("日時のマイクロ秒への切り捨て（#1287、docs/plans/issue-1023-plan.md D12）")
  class Truncation {

    @Test
    @DisplayName("ナノ秒を含む評価日時で評価したとき、評価日時・作成日時・更新日時はマイクロ秒に切り捨てた値になる")
    void shouldTruncateEvaluatedAtOnEvaluate() {
      PriorityScore score =
          PriorityScore.evaluate(SCORE_ID, BACKLOG_ITEM_ID, 7, FIRST_EVALUATOR, AT_WITH_NANOS);

      assertThat(score.getEvaluatedAt()).isEqualTo(AT_TRUNCATED).isNotEqualTo(AT_WITH_NANOS);
      assertThat(score.getCreatedAt()).isEqualTo(AT_TRUNCATED);
      assertThat(score.getUpdatedAt()).isEqualTo(AT_TRUNCATED);
    }

    @Test
    @DisplayName("ナノ秒を含む評価日時で評価し直したとき、評価日時・更新日時はマイクロ秒に切り捨てた値になる")
    void shouldTruncateEvaluatedAtOnReevaluate() {
      PriorityScore score = evaluated(7);

      score.reevaluate(3, SECOND_EVALUATOR, AT_WITH_NANOS);

      assertThat(score.getEvaluatedAt()).isEqualTo(AT_TRUNCATED).isNotEqualTo(AT_WITH_NANOS);
      assertThat(score.getUpdatedAt()).isEqualTo(AT_TRUNCATED);
    }
  }

  @Test
  @DisplayName("計算スコアの範囲の定数は0.00〜100.00、整数部3桁・小数部2桁、優先順位の下限は1（BR-PR-02、docs/plans/issue-1023-plan.md D6・D7）")
  void shouldDefineCalculationConstants() {
    assertThat(SCORE_MIN).isEqualByComparingTo("0");
    assertThat(SCORE_MAX).isEqualByComparingTo("100");
    assertThat(PriorityScore.CALCULATED_SCORE_INTEGER_DIGITS).isEqualTo(3);
    assertThat(PriorityScore.CALCULATED_SCORE_FRACTION_DIGITS).isEqualTo(2);
    assertThat(PriorityScore.PRIORITY_MIN).isEqualTo(1);
  }

  @Nested
  @DisplayName("優先順位の計算結果の記録（calculate、UC-PR-008 基本フロー3・後置条件、INF-PR-02 評価済み → 未決定）")
  class Calculate {

    @Test
    @DisplayName("評価しただけのスコアは、計算スコア・優先順位・計算者・計算日時を持たない（計算前の行）")
    void shouldHaveNoCalculationBeforeCalculate() {
      PriorityScore score = evaluated(7);

      assertThat(score.getCalculatedScore()).isNull();
      assertThat(score.getPriority()).isNull();
      assertThat(score.getCalculatedBy()).isNull();
      assertThat(score.getCalculatedAt()).isNull();
    }

    @Test
    @DisplayName("計算結果を記録したとき、計算スコア・優先順位・計算者・計算日時を持ち、状態は未決定（UNDECIDED）、更新日時は計算日時になる（INF-PR-02 #7・#8、M5）")
    void shouldRecordCalculation() {
      PriorityScore score = evaluated(7);

      score.calculate(new BigDecimal("72.50"), 3, CALCULATOR, THIRD_AT);

      assertThat(score.getCalculatedScore()).isEqualByComparingTo("72.50");
      assertThat(score.getPriority()).isEqualTo(3);
      assertThat(score.getCalculatedBy()).isEqualTo(CALCULATOR);
      assertThat(score.getCalculatedAt()).isEqualTo(THIRD_AT);
      assertThat(score.getStatus()).isEqualTo(PriorityScoreStatus.UNDECIDED);
      assertThat(score.getUpdatedAt()).isEqualTo(THIRD_AT);
    }

    @Test
    @DisplayName("計算結果を記録しても、ID・要求項目ID・価値スコア・評価者・評価日時・作成日時は変わらない（評価の記録を上書きしない）")
    void shouldKeepEvaluation() {
      PriorityScore score = evaluated(7);

      score.calculate(new BigDecimal("72.50"), 3, CALCULATOR, THIRD_AT);

      assertThat(score.getId()).isEqualTo(SCORE_ID);
      assertThat(score.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(score.getValueScore()).isEqualTo(7);
      assertThat(score.getEvaluatedBy()).isEqualTo(FIRST_EVALUATOR);
      assertThat(score.getEvaluatedAt()).isEqualTo(FIRST_AT);
      assertThat(score.getCreatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("ナノ秒を含む計算日時で記録したとき、計算日時と更新日時はマイクロ秒に切り捨てた値になる（#1287、D11）")
    void shouldTruncateCalculatedAt() {
      PriorityScore score = evaluated(7);

      score.calculate(new BigDecimal("72.50"), 3, CALCULATOR, AT_WITH_NANOS);

      assertThat(score.getCalculatedAt()).isEqualTo(AT_TRUNCATED).isNotEqualTo(AT_WITH_NANOS);
      assertThat(score.getUpdatedAt()).isEqualTo(AT_TRUNCATED);
    }

    @Test
    @DisplayName("未決定のスコアを計算し直したとき、拒否せず新しい計算結果に置き換え、状態は未決定のまま（再計算を許す、M5）")
    void shouldAllowRecalculation() {
      PriorityScore score = evaluated(7);
      score.calculate(new BigDecimal("72.50"), 3, CALCULATOR, FIRST_AT);

      score.calculate(new BigDecimal("40.00"), 5, SECOND_EVALUATOR, THIRD_AT);

      assertThat(score.getCalculatedScore()).isEqualByComparingTo("40.00");
      assertThat(score.getPriority()).isEqualTo(5);
      assertThat(score.getCalculatedBy()).isEqualTo(SECOND_EVALUATOR);
      assertThat(score.getCalculatedAt()).isEqualTo(THIRD_AT);
      assertThat(score.getStatus()).isEqualTo(PriorityScoreStatus.UNDECIDED);
    }

    @Test
    @DisplayName("計算スコアが下限・上限ちょうど、優先順位が下限ちょうどのとき、記録できる（BR-PR-02 境界値）")
    void shouldAcceptBoundaries() {
      PriorityScore score = evaluated(7);

      score.calculate(SCORE_MIN, PriorityScore.PRIORITY_MIN, CALCULATOR, THIRD_AT);
      assertThat(score.getCalculatedScore()).isEqualByComparingTo(SCORE_MIN);
      assertThat(score.getPriority()).isEqualTo(PriorityScore.PRIORITY_MIN);

      score.calculate(SCORE_MAX, PriorityScore.PRIORITY_MIN, CALCULATOR, THIRD_AT);
      assertThat(score.getCalculatedScore()).isEqualByComparingTo(SCORE_MAX);
    }

    @Test
    @DisplayName("計算スコアが下限より0.01小さい・上限より0.01大きいとき、IllegalArgumentExceptionとなり、何も書き換えない（BR-PR-02）")
    void shouldRejectOutOfRangeScoreWithoutChanging() {
      PriorityScore score = evaluated(7);
      BigDecimal belowMin = SCORE_MIN.subtract(new BigDecimal("0.01"));
      BigDecimal aboveMax = SCORE_MAX.add(new BigDecimal("0.01"));

      assertThatThrownBy(() -> score.calculate(belowMin, 1, CALCULATOR, THIRD_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> score.calculate(aboveMax, 1, CALCULATOR, THIRD_AT))
          .isInstanceOf(IllegalArgumentException.class);

      assertNotCalculated(score);
    }

    @Test
    @DisplayName("優先順位が下限より1小さい（0）とき、IllegalArgumentExceptionとなり、何も書き換えない（優先順位は1から、D6）")
    void shouldRejectPriorityBelowMinWithoutChanging() {
      PriorityScore score = evaluated(7);

      assertThatThrownBy(
              () ->
                  score.calculate(
                      new BigDecimal("50.00"), PriorityScore.PRIORITY_MIN - 1, CALCULATOR, THIRD_AT))
          .isInstanceOf(IllegalArgumentException.class);

      assertNotCalculated(score);
    }

    @Test
    @DisplayName("計算スコア・計算者・計算日時のいずれかがnullのとき、NullPointerExceptionとなる")
    void shouldRejectNullArguments() {
      PriorityScore score = evaluated(7);

      assertThatThrownBy(() -> score.calculate(null, 1, CALCULATOR, THIRD_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> score.calculate(new BigDecimal("50.00"), 1, null, THIRD_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> score.calculate(new BigDecimal("50.00"), 1, CALCULATOR, null))
          .isInstanceOf(NullPointerException.class);
    }

    private void assertNotCalculated(PriorityScore score) {
      assertThat(score.getCalculatedScore()).isNull();
      assertThat(score.getPriority()).isNull();
      assertThat(score.getCalculatedBy()).isNull();
      assertThat(score.getCalculatedAt()).isNull();
      assertThat(score.getStatus()).isEqualTo(PriorityScoreStatus.EVALUATING);
      assertThat(score.getUpdatedAt()).isEqualTo(FIRST_AT);
    }
  }
}
