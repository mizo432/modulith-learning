package undecided.agiloom.priorityDecision.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * コスト見積り（INF-PR-05）の単体テスト（UC-PR-007 コストを見積もる）。
 *
 * <p>1 つの要求項目（バックログアイテム）にコスト見積りは 1 つだけで、見積もり直すと同じ見積りを更新する（INF-PR-05 単一性・状態遷移
 * 「見積もり済み → 見積もり済み」、BUC-PR-02 アクティビティ6、docs/plans/issue-1022-plan.md M6・M10）。実装コストは必須、維持コストは
 * 任意で、値があるときだけ検証する（M3）。どちらも {@link CostEstimate#COST_MIN} 以上 {@link CostEstimate#COST_MAX} 以下の整数とする
 * （INF-PR-05 Integer、M4）。単位（人日・ストーリーポイント）は必須（UC-PR-007 制約1、M5）。見積もり直しは本文全体の置き換えとし、
 * 省略した維持コストは null になる（計画の設計判断）。見積もり者と見積もり日時を記録し（BUC-PR-02 制約2）、日時は集約にセットする
 * 時点でマイクロ秒に切り捨てる（spec1022-task.md 注意事項、#1287）。範囲と最大文字数は定数を参照し、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("コスト見積りの単体テスト（UC-PR-007、INF-PR-05）")
class CostEstimateTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId COST_ID = SnowflakeId.of(9801L);
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId FIRST_ESTIMATOR = SnowflakeId.of(8003L);
  private static final SnowflakeId SECOND_ESTIMATOR = SnowflakeId.of(8004L);
  private static final LocalDateTime FIRST_AT = LocalDateTime.of(2026, 12, 20, 10, 30);
  private static final LocalDateTime SECOND_AT = LocalDateTime.of(2026, 12, 21, 15, 45);

  /** マイクロ秒より細かい値（ナノ秒）を含む日時。 */
  private static final LocalDateTime FIRST_AT_WITH_NANOS =
      LocalDateTime.of(2026, 12, 20, 10, 30, 15, 123_456_789);

  private static final LocalDateTime SECOND_AT_WITH_NANOS =
      LocalDateTime.of(2026, 12, 21, 15, 45, 30, 987_654_321);

  private static CostEstimate estimated(int implementationCost, @Nullable Integer maintenanceCost) {
    return CostEstimate.estimate(
        COST_ID,
        BACKLOG_ITEM_ID,
        implementationCost,
        maintenanceCost,
        CostUnit.PERSON_DAY,
        FIRST_ESTIMATOR,
        FIRST_AT);
  }

  @Test
  @DisplayName("列と検証の定数は、コスト1〜Integerの上限（整数部はその桁数）・単位VARCHAR(20)（docs/plans/issue-1022-plan.md M4・M5、INF-PR-05 Integer）")
  void shouldDefineConstants() {
    assertThat(CostEstimate.COST_MIN).isEqualTo(1);
    assertThat(CostEstimate.COST_MAX).isEqualTo(Integer.MAX_VALUE);
    assertThat(CostEstimate.COST_INTEGER_DIGITS)
        .isEqualTo(String.valueOf(Integer.MAX_VALUE).length());
    assertThat(CostEstimate.COST_UNIT_MAX_LENGTH).isEqualTo(20);
  }

  @Nested
  @DisplayName("初めての見積もり（estimate、基本フロー3〜5）")
  class Estimate {

    @Test
    @DisplayName("見積もったとき、ID・要求項目ID・実装コスト・維持コスト・単位・見積もり者・見積もり日時を持つ（INF-PR-05 属性、BUC-PR-02 制約2）")
    void shouldCreateEstimate() {
      CostEstimate estimate =
          CostEstimate.estimate(
              COST_ID, BACKLOG_ITEM_ID, 5, 3, CostUnit.STORY_POINT, FIRST_ESTIMATOR, FIRST_AT);

      assertThat(estimate.getId()).isEqualTo(COST_ID);
      assertThat(estimate.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(estimate.getImplementationCost()).isEqualTo(5);
      assertThat(estimate.getMaintenanceCost()).isEqualTo(3);
      assertThat(estimate.getCostUnit()).isEqualTo(CostUnit.STORY_POINT);
      assertThat(estimate.getEstimatedBy()).isEqualTo(FIRST_ESTIMATOR);
      assertThat(estimate.getEstimatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("見積もったとき、作成日時と更新日時は見積もり日時になり、versionは保存前のためnullのまま")
    void shouldSetTimestampsToEstimatedAt() {
      CostEstimate estimate = estimated(5, null);

      assertThat(estimate.getCreatedAt()).isEqualTo(FIRST_AT);
      assertThat(estimate.getUpdatedAt()).isEqualTo(FIRST_AT);
      assertThat(estimate.getVersion()).isNull();
    }

    @Test
    @DisplayName("2つの単位のどれでも見積もれる（UC-PR-007 制約1）")
    void shouldAcceptAllCostUnits() {
      for (CostUnit unit : CostUnit.values()) {
        CostEstimate estimate =
            CostEstimate.estimate(
                COST_ID, BACKLOG_ITEM_ID, 5, null, unit, FIRST_ESTIMATOR, FIRST_AT);

        assertThat(estimate.getCostUnit()).isEqualTo(unit);
      }
    }

    @Test
    @DisplayName("維持コストを省略（null）しても見積もれ、nullのまま持つ（必須は実装コストだけ、M3）")
    void shouldAcceptMissingMaintenanceCost() {
      CostEstimate estimate = estimated(5, null);

      assertThat(estimate.getImplementationCost()).isEqualTo(5);
      assertThat(estimate.getMaintenanceCost()).isNull();
    }

    @Test
    @DisplayName("実装コスト・維持コストは下限COST_MINと上限COST_MAXを含めて受け付ける（INF-PR-05 Integer、M4）")
    void shouldAcceptBoundaries() {
      CostEstimate min = estimated(CostEstimate.COST_MIN, CostEstimate.COST_MIN);
      CostEstimate max = estimated(CostEstimate.COST_MAX, CostEstimate.COST_MAX);

      assertThat(min.getImplementationCost()).isEqualTo(CostEstimate.COST_MIN);
      assertThat(min.getMaintenanceCost()).isEqualTo(CostEstimate.COST_MIN);
      assertThat(max.getImplementationCost()).isEqualTo(CostEstimate.COST_MAX);
      assertThat(max.getMaintenanceCost()).isEqualTo(CostEstimate.COST_MAX);
    }

    @Test
    @DisplayName("実装コストが下限より小さい（0・負数）とき、IllegalArgumentExceptionとなる（1以上、M4）")
    void shouldRejectImplementationCostBelowMin() {
      assertThatThrownBy(() -> estimated(CostEstimate.COST_MIN - 1, null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> estimated(-1, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("維持コストが下限より小さい（0・負数）とき、IllegalArgumentExceptionとなる（値があるときだけ検証する、M3・M4）")
    void shouldRejectMaintenanceCostBelowMin() {
      assertThatThrownBy(() -> estimated(5, CostEstimate.COST_MIN - 1))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> estimated(5, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("見積もり日時がナノ秒を含むとき、見積もり日時・作成日時・更新日時はマイクロ秒に切り捨てた値になる（#1287）")
    void shouldTruncateEstimatedAtToMicros() {
      CostEstimate estimate =
          CostEstimate.estimate(
              COST_ID,
              BACKLOG_ITEM_ID,
              5,
              null,
              CostUnit.PERSON_DAY,
              FIRST_ESTIMATOR,
              FIRST_AT_WITH_NANOS);

      LocalDateTime expected = FIRST_AT_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
      assertThat(expected.getNano()).isEqualTo(123_456_000);
      assertThat(estimate.getEstimatedAt()).isEqualTo(expected);
      assertThat(estimate.getCreatedAt()).isEqualTo(expected);
      assertThat(estimate.getUpdatedAt()).isEqualTo(expected);
    }

    @Test
    @DisplayName("ID・要求項目ID・単位・見積もり者・見積もり日時のいずれかがnullのとき、NullPointerExceptionとなる（INF-PR-05 必須属性、M5）")
    void shouldRejectNullArguments() {
      assertThatThrownBy(
              () ->
                  CostEstimate.estimate(
                      null, BACKLOG_ITEM_ID, 5, null, CostUnit.PERSON_DAY, FIRST_ESTIMATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  CostEstimate.estimate(
                      COST_ID, null, 5, null, CostUnit.PERSON_DAY, FIRST_ESTIMATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  CostEstimate.estimate(
                      COST_ID, BACKLOG_ITEM_ID, 5, null, null, FIRST_ESTIMATOR, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  CostEstimate.estimate(
                      COST_ID, BACKLOG_ITEM_ID, 5, null, CostUnit.PERSON_DAY, null, FIRST_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  CostEstimate.estimate(
                      COST_ID,
                      BACKLOG_ITEM_ID,
                      5,
                      null,
                      CostUnit.PERSON_DAY,
                      FIRST_ESTIMATOR,
                      null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("見積もり直し（reestimate、INF-PR-05 見積もり済み → 見積もり済み、BUC-PR-02 アクティビティ6・制約2、M6・M10）")
  class Reestimate {

    @Test
    @DisplayName("見積もり直したとき、同じ見積り（ID・要求項目ID）のまま実装コスト・維持コスト・単位・見積もり者・見積もり日時・更新日時が新しい値になり、作成日時は変わらない")
    void shouldUpdateSameEstimate() {
      CostEstimate estimate = estimated(5, 3);

      estimate.reestimate(8, 2, CostUnit.STORY_POINT, SECOND_ESTIMATOR, SECOND_AT);

      assertThat(estimate.getId()).isEqualTo(COST_ID);
      assertThat(estimate.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(estimate.getImplementationCost()).isEqualTo(8);
      assertThat(estimate.getMaintenanceCost()).isEqualTo(2);
      assertThat(estimate.getCostUnit()).isEqualTo(CostUnit.STORY_POINT);
      assertThat(estimate.getEstimatedBy()).isEqualTo(SECOND_ESTIMATOR);
      assertThat(estimate.getEstimatedAt()).isEqualTo(SECOND_AT);
      assertThat(estimate.getUpdatedAt()).isEqualTo(SECOND_AT);
      assertThat(estimate.getCreatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("維持コストを省略（null）して見積もり直したとき、前回の値を残さずnullになる（PUTの置き換え、計画の設計判断）")
    void shouldClearOmittedMaintenanceCost() {
      CostEstimate estimate = estimated(5, 3);

      estimate.reestimate(5, null, CostUnit.PERSON_DAY, SECOND_ESTIMATOR, SECOND_AT);

      assertThat(estimate.getMaintenanceCost()).isNull();
    }

    @Test
    @DisplayName("同じ値で見積もり直したときも、見積もり者と見積もり日時を記録し直す（BUC-PR-02 制約2、#1020 D8・#1021 D10と同じ扱い）")
    void shouldRecordEstimatorEvenWhenValuesUnchanged() {
      CostEstimate estimate = estimated(5, 3);

      estimate.reestimate(5, 3, CostUnit.PERSON_DAY, SECOND_ESTIMATOR, SECOND_AT);

      assertThat(estimate.getImplementationCost()).isEqualTo(5);
      assertThat(estimate.getEstimatedBy()).isEqualTo(SECOND_ESTIMATOR);
      assertThat(estimate.getEstimatedAt()).isEqualTo(SECOND_AT);
      assertThat(estimate.getUpdatedAt()).isEqualTo(SECOND_AT);
    }

    @Test
    @DisplayName("見積もり直しでも、下限より小さい実装コスト・維持コストはIllegalArgumentExceptionとなり、前回の値を書き換えない（M4）")
    void shouldRejectInvalidValuesWithoutChange() {
      CostEstimate estimate = estimated(5, 3);

      assertThatThrownBy(
              () ->
                  estimate.reestimate(
                      CostEstimate.COST_MIN - 1,
                      null,
                      CostUnit.STORY_POINT,
                      SECOND_ESTIMATOR,
                      SECOND_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () ->
                  estimate.reestimate(
                      8, CostEstimate.COST_MIN - 1, CostUnit.STORY_POINT, SECOND_ESTIMATOR, SECOND_AT))
          .isInstanceOf(IllegalArgumentException.class);

      assertThat(estimate.getImplementationCost()).isEqualTo(5);
      assertThat(estimate.getMaintenanceCost()).isEqualTo(3);
      assertThat(estimate.getCostUnit()).isEqualTo(CostUnit.PERSON_DAY);
      assertThat(estimate.getEstimatedBy()).isEqualTo(FIRST_ESTIMATOR);
      assertThat(estimate.getEstimatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("見積もり直しの見積もり日時がナノ秒を含むとき、見積もり日時・更新日時はマイクロ秒に切り捨てた値になり、作成日時は元のまま（#1287）")
    void shouldTruncateEstimatedAtToMicros() {
      CostEstimate estimate = estimated(5, null);

      estimate.reestimate(8, null, CostUnit.PERSON_DAY, SECOND_ESTIMATOR, SECOND_AT_WITH_NANOS);

      LocalDateTime expected = SECOND_AT_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
      assertThat(expected.getNano()).isEqualTo(987_654_000);
      assertThat(estimate.getEstimatedAt()).isEqualTo(expected);
      assertThat(estimate.getUpdatedAt()).isEqualTo(expected);
      assertThat(estimate.getCreatedAt()).isEqualTo(FIRST_AT);
    }

    @Test
    @DisplayName("単位・見積もり者・見積もり日時がnullのとき、NullPointerExceptionとなる")
    void shouldRejectNullArguments() {
      CostEstimate estimate = estimated(5, null);

      assertThatThrownBy(() -> estimate.reestimate(5, null, null, SECOND_ESTIMATOR, SECOND_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> estimate.reestimate(5, null, CostUnit.PERSON_DAY, null, SECOND_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> estimate.reestimate(5, null, CostUnit.PERSON_DAY, SECOND_ESTIMATOR, null))
          .isInstanceOf(NullPointerException.class);
    }
  }
}
