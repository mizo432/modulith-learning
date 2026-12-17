package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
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
}
