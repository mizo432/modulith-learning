package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リスク評価結果（INF-PR-04）の単体テスト（UC-PR-006 リスクを評価する）。
 *
 * <p>1 つの要求項目（バックログアイテム）にリスク評価結果は 1 つだけで、評価し直すと同じ評価結果を更新する（BUC-PR-02 アクティビティ6、
 * docs/plans/issue-1021-plan.md M7）。リスクレベルは必須（UC-PR-006 代替フロー4a・制約1）、発生確率（0〜1）と影響度（1〜10）は任意で、
 * 値があるときだけ範囲と小数の桁数を検証する（M3）。値は小数 2 桁の尺度にそろえて持つ（DB の NUMERIC との往復で表記がずれないため、M4）。
 * 評価し直しは本文全体の置き換えとし、省略した発生確率・影響度は null になる（PUT の置き換えの意味、計画の設計判断）。評価者と評価日時を
 * 記録し（BUC-PR-02 制約2）、日時は集約にセットする時点でマイクロ秒に切り捨てる（spec1021-task.md 実装方針）。範囲と桁数は定数を
 * 参照し、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("リスク評価結果の単体テスト（UC-PR-006、INF-PR-04）")
class RiskAssessmentTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId ASSESSMENT_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId FIRST_EVALUATOR = SnowflakeId.of(8001L);
  private static final SnowflakeId SECOND_EVALUATOR = SnowflakeId.of(8002L);
  private static final LocalDateTime FIRST_AT = LocalDateTime.of(2026, 12, 20, 10, 30);
  private static final LocalDateTime SECOND_AT = LocalDateTime.of(2026, 12, 21, 15, 45);

  /** マイクロ秒より細かい値（ナノ秒）を含む日時。 */
  private static final LocalDateTime FIRST_AT_WITH_NANOS =
      LocalDateTime.of(2026, 12, 20, 10, 30, 15, 123_456_789);

  private static final LocalDateTime SECOND_AT_WITH_NANOS =
      LocalDateTime.of(2026, 12, 21, 15, 45, 30, 987_654_321);

  /** 最小の刻み（小数 FRACTION_DIGITS 桁の 1）。 */
  private static final BigDecimal STEP = BigDecimal.ONE.movePointLeft(RiskAssessment.FRACTION_DIGITS);

  private static BigDecimal decimal(String value) {
    return new BigDecimal(value);
  }

  /** 小数の桁数が FRACTION_DIGITS を 1 桁超える値（例: 0.001）。 */
  private static BigDecimal tooPrecise(String base) {
    return decimal(base).add(STEP.movePointLeft(1));
  }

  private static RiskAssessment evaluated(
      @Nullable BigDecimal probability, @Nullable BigDecimal impact) {
    return RiskAssessment.evaluate(
        ASSESSMENT_ID,
        BACKLOG_ITEM_ID,
        RiskLevel.HIGH,
        probability,
        impact,
        FIRST_EVALUATOR,
        FIRST_AT);
  }

  @Test
  @DisplayName("列と検証の定数は、リスクレベルVARCHAR(20)・発生確率0.00〜1.00（整数1桁）・影響度1.00〜10.00（整数2桁）・小数2桁（docs/plans/issue-1021-plan.md M4、INF-PR-04）")
  void shouldDefineConstants() {
    assertThat(RiskAssessment.RISK_LEVEL_MAX_LENGTH).isEqualTo(20);
    assertThat(decimal(RiskAssessment.PROBABILITY_MIN)).isEqualByComparingTo("0");
    assertThat(decimal(RiskAssessment.PROBABILITY_MAX)).isEqualByComparingTo("1");
    assertThat(RiskAssessment.PROBABILITY_INTEGER_DIGITS).isEqualTo(1);
    assertThat(decimal(RiskAssessment.IMPACT_MIN)).isEqualByComparingTo("1");
    assertThat(decimal(RiskAssessment.IMPACT_MAX)).isEqualByComparingTo("10");
    assertThat(RiskAssessment.IMPACT_INTEGER_DIGITS).isEqualTo(2);
    assertThat(RiskAssessment.FRACTION_DIGITS).isEqualTo(2);
  }

  @Nested
  @DisplayName("初めての評価（evaluate、基本フロー3〜6）")
  class Evaluate {

    @Test
    @DisplayName("評価したとき、ID・要求項目ID・リスクレベル・発生確率・影響度・評価者・評価日時を持つ（INF-PR-04 属性、BUC-PR-02 制約2）")
    void shouldCreateAssessment() {
      RiskAssessment assessment = evaluated(decimal("0.30"), decimal("7.50"));

      assertThat(assessment.getId()).isEqualTo(ASSESSMENT_ID);
      assertThat(assessment.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(assessment.getRiskLevel()).isEqualTo(RiskLevel.HIGH);
      assertThat(assessment.getProbability()).isEqualByComparingTo("0.30");
      assertThat(assessment.getImpact()).isEqualByComparingTo("7.50");
      assertThat(assessment.getEvaluatedBy()).isEqualTo(FIRST_EVALUATOR);
      assertThat(assessment.getEvaluatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("評価したとき、作成日時と更新日時は評価日時になり、versionは保存前のためnullのまま")
    void shouldSetTimestampsToEvaluatedAt() {
      RiskAssessment assessment = evaluated(null, null);

      assertThat(assessment.getCreatedAt()).isEqualTo(FIRST_AT);
      assertThat(assessment.getUpdatedAt()).isEqualTo(FIRST_AT);
      assertThat(assessment.getVersion()).isNull();
    }

    @Test
    @DisplayName("3つのリスクレベルのどれでも評価できる（UC-PR-006 制約1）")
    void shouldAcceptAllRiskLevels() {
      for (RiskLevel level : RiskLevel.values()) {
        RiskAssessment assessment =
            RiskAssessment.evaluate(
                ASSESSMENT_ID, BACKLOG_ITEM_ID, level, null, null, FIRST_EVALUATOR, FIRST_AT);

        assertThat(assessment.getRiskLevel()).isEqualTo(level);
      }
    }

    @Test
    @DisplayName("発生確率と影響度を省略（null）しても評価でき、どちらもnullのまま持つ（必須はリスクレベルだけ、M3）")
    void shouldAcceptMissingProbabilityAndImpact() {
      RiskAssessment assessment = evaluated(null, null);

      assertThat(assessment.getProbability()).isNull();
      assertThat(assessment.getImpact()).isNull();
    }

    @Test
    @DisplayName("発生確率・影響度は小数2桁の尺度にそろえて持つ（0.3→0.30、7.5→7.50、DBのNUMERICとの往復で表記をそろえる、M4）")
    void shouldNormalizeScale() {
      RiskAssessment assessment = evaluated(decimal("0.3"), decimal("7.5"));

      assertThat(assessment.getProbability()).isEqualTo(decimal("0.30"));
      assertThat(assessment.getImpact()).isEqualTo(decimal("7.50"));
    }

    @Test
    @DisplayName("発生確率は下限PROBABILITY_MINと上限PROBABILITY_MAXを含めて受け付ける（INF-PR-04 0〜1）")
    void shouldAcceptProbabilityBoundaries() {
      assertThat(evaluated(decimal(RiskAssessment.PROBABILITY_MIN), null).getProbability())
          .isEqualByComparingTo(RiskAssessment.PROBABILITY_MIN);
      assertThat(evaluated(decimal(RiskAssessment.PROBABILITY_MAX), null).getProbability())
          .isEqualByComparingTo(RiskAssessment.PROBABILITY_MAX);
    }

    @Test
    @DisplayName("影響度は下限IMPACT_MINと上限IMPACT_MAXを含めて受け付ける（INF-PR-04 1〜10）")
    void shouldAcceptImpactBoundaries() {
      assertThat(evaluated(null, decimal(RiskAssessment.IMPACT_MIN)).getImpact())
          .isEqualByComparingTo(RiskAssessment.IMPACT_MIN);
      assertThat(evaluated(null, decimal(RiskAssessment.IMPACT_MAX)).getImpact())
          .isEqualByComparingTo(RiskAssessment.IMPACT_MAX);
    }

    @Test
    @DisplayName("発生確率が下限より小さい・上限より大きいとき、IllegalArgumentExceptionとなる（INF-PR-04 0〜1）")
    void shouldRejectProbabilityOutOfRange() {
      BigDecimal belowMin = decimal(RiskAssessment.PROBABILITY_MIN).subtract(STEP);
      BigDecimal aboveMax = decimal(RiskAssessment.PROBABILITY_MAX).add(STEP);

      assertThatThrownBy(() -> evaluated(belowMin, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> evaluated(aboveMax, null))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("影響度が下限より小さい・上限より大きいとき、IllegalArgumentExceptionとなる（INF-PR-04 1〜10）")
    void shouldRejectImpactOutOfRange() {
      BigDecimal belowMin = decimal(RiskAssessment.IMPACT_MIN).subtract(STEP);
      BigDecimal aboveMax = decimal(RiskAssessment.IMPACT_MAX).add(STEP);

      assertThatThrownBy(() -> evaluated(null, belowMin))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> evaluated(null, aboveMax))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("発生確率・影響度の小数がFRACTION_DIGITS桁を超えるとき、丸めずにIllegalArgumentExceptionとなる（M4）")
    void shouldRejectTooPreciseValues() {
      assertThatThrownBy(() -> evaluated(tooPrecise("0.30"), null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> evaluated(null, tooPrecise("5.50")))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("評価日時がナノ秒を含むとき、評価日時・作成日時・更新日時はマイクロ秒に切り捨てた値になる（spec 実装方針）")
    void shouldTruncateEvaluatedAtToMicros() {
      RiskAssessment assessment =
          RiskAssessment.evaluate(
              ASSESSMENT_ID,
              BACKLOG_ITEM_ID,
              RiskLevel.HIGH,
              null,
              null,
              FIRST_EVALUATOR,
              FIRST_AT_WITH_NANOS);

      LocalDateTime expected = FIRST_AT_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
      assertThat(expected.getNano()).isEqualTo(123_456_000);
      assertThat(assessment.getEvaluatedAt()).isEqualTo(expected);
      assertThat(assessment.getCreatedAt()).isEqualTo(expected);
      assertThat(assessment.getUpdatedAt()).isEqualTo(expected);
    }

    @Test
    @DisplayName("ID・要求項目ID・リスクレベル・評価者・評価日時のいずれかがnullのとき、NullPointerExceptionとなる（代替フロー4a、INF-PR-04 必須属性）")
    void shouldRejectNullArguments() {
      assertThatThrownBy(
              () ->
                  RiskAssessment.evaluate(
                      null, BACKLOG_ITEM_ID, RiskLevel.HIGH, null, null, FIRST_EVALUATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  RiskAssessment.evaluate(
                      ASSESSMENT_ID, null, RiskLevel.HIGH, null, null, FIRST_EVALUATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  RiskAssessment.evaluate(
                      ASSESSMENT_ID, BACKLOG_ITEM_ID, null, null, null, FIRST_EVALUATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  RiskAssessment.evaluate(
                      ASSESSMENT_ID, BACKLOG_ITEM_ID, RiskLevel.HIGH, null, null, null, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  RiskAssessment.evaluate(
                      ASSESSMENT_ID,
                      BACKLOG_ITEM_ID,
                      RiskLevel.HIGH,
                      null,
                      null,
                      FIRST_EVALUATOR,
                      null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("評価し直し（reevaluate、BUC-PR-02 アクティビティ6・制約2、M7）")
  class Reevaluate {

    @Test
    @DisplayName("評価し直したとき、同じ評価結果（ID・要求項目ID）のままリスクレベル・発生確率・影響度・評価者・評価日時・更新日時が新しい値になり、作成日時は変わらない")
    void shouldUpdateSameAssessment() {
      RiskAssessment assessment = evaluated(decimal("0.30"), decimal("7.50"));

      assessment.reevaluate(
          RiskLevel.LOW, decimal("0.10"), decimal("2.00"), SECOND_EVALUATOR, SECOND_AT);

      assertThat(assessment.getId()).isEqualTo(ASSESSMENT_ID);
      assertThat(assessment.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(assessment.getRiskLevel()).isEqualTo(RiskLevel.LOW);
      assertThat(assessment.getProbability()).isEqualByComparingTo("0.10");
      assertThat(assessment.getImpact()).isEqualByComparingTo("2.00");
      assertThat(assessment.getEvaluatedBy()).isEqualTo(SECOND_EVALUATOR);
      assertThat(assessment.getEvaluatedAt()).isEqualTo(SECOND_AT);
      assertThat(assessment.getUpdatedAt()).isEqualTo(SECOND_AT);
      assertThat(assessment.getCreatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("発生確率・影響度を省略（null）して評価し直したとき、前回の値を残さずnullになる（PUTの置き換え、計画の設計判断）")
    void shouldClearOmittedValues() {
      RiskAssessment assessment = evaluated(decimal("0.30"), decimal("7.50"));

      assessment.reevaluate(RiskLevel.MEDIUM, null, null, SECOND_EVALUATOR, SECOND_AT);

      assertThat(assessment.getProbability()).isNull();
      assertThat(assessment.getImpact()).isNull();
    }

    @Test
    @DisplayName("同じ値で評価し直したときも、評価者と評価日時を記録し直す（BUC-PR-02 制約2、#1020 D8と同じ扱い）")
    void shouldRecordEvaluatorEvenWhenValuesUnchanged() {
      RiskAssessment assessment = evaluated(decimal("0.30"), decimal("7.50"));

      assessment.reevaluate(
          RiskLevel.HIGH, decimal("0.30"), decimal("7.50"), SECOND_EVALUATOR, SECOND_AT);

      assertThat(assessment.getRiskLevel()).isEqualTo(RiskLevel.HIGH);
      assertThat(assessment.getEvaluatedBy()).isEqualTo(SECOND_EVALUATOR);
      assertThat(assessment.getEvaluatedAt()).isEqualTo(SECOND_AT);
      assertThat(assessment.getUpdatedAt()).isEqualTo(SECOND_AT);
    }

    @Test
    @DisplayName("評価し直しでも、発生確率・影響度は小数2桁の尺度にそろえる（M4）")
    void shouldNormalizeScale() {
      RiskAssessment assessment = evaluated(null, null);

      assessment.reevaluate(
          RiskLevel.HIGH, decimal("1"), decimal("10"), SECOND_EVALUATOR, SECOND_AT);

      assertThat(assessment.getProbability()).isEqualTo(decimal("1.00"));
      assertThat(assessment.getImpact()).isEqualTo(decimal("10.00"));
    }

    @Test
    @DisplayName("評価し直しでも、範囲外・小数の桁数超過の発生確率・影響度はIllegalArgumentExceptionとなる（INF-PR-04、M4）")
    void shouldRejectInvalidValues() {
      RiskAssessment assessment = evaluated(null, null);
      BigDecimal probabilityAboveMax = decimal(RiskAssessment.PROBABILITY_MAX).add(STEP);
      BigDecimal impactBelowMin = decimal(RiskAssessment.IMPACT_MIN).subtract(STEP);

      assertThatThrownBy(
              () ->
                  assessment.reevaluate(
                      RiskLevel.HIGH, probabilityAboveMax, null, SECOND_EVALUATOR, SECOND_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () ->
                  assessment.reevaluate(
                      RiskLevel.HIGH, null, impactBelowMin, SECOND_EVALUATOR, SECOND_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () ->
                  assessment.reevaluate(
                      RiskLevel.HIGH, tooPrecise("0.30"), null, SECOND_EVALUATOR, SECOND_AT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("評価し直しの評価日時がナノ秒を含むとき、評価日時・更新日時はマイクロ秒に切り捨てた値になり、作成日時は元のまま（spec 実装方針）")
    void shouldTruncateEvaluatedAtToMicros() {
      RiskAssessment assessment = evaluated(null, null);

      assessment.reevaluate(RiskLevel.LOW, null, null, SECOND_EVALUATOR, SECOND_AT_WITH_NANOS);

      LocalDateTime expected = SECOND_AT_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
      assertThat(expected.getNano()).isEqualTo(987_654_000);
      assertThat(assessment.getEvaluatedAt()).isEqualTo(expected);
      assertThat(assessment.getUpdatedAt()).isEqualTo(expected);
      assertThat(assessment.getCreatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("リスクレベル・評価者・評価日時がnullのとき、NullPointerExceptionとなる（代替フロー4a）")
    void shouldRejectNullArguments() {
      RiskAssessment assessment = evaluated(null, null);

      assertThatThrownBy(
              () -> assessment.reevaluate(null, null, null, SECOND_EVALUATOR, SECOND_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> assessment.reevaluate(RiskLevel.LOW, null, null, null, SECOND_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> assessment.reevaluate(RiskLevel.LOW, null, null, SECOND_EVALUATOR, null))
          .isInstanceOf(NullPointerException.class);
    }
  }
}
