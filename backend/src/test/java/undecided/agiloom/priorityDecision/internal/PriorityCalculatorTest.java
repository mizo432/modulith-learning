package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位の計算（{@code PriorityCalculator}）の単体テスト（UC-PR-008 基本フロー3、制約1「評価基準の重み付けに基づいて計算する」）。
 *
 * <p>計算式は docs/plans/issue-1023-plan.md D5 に従う。スコア ＝ Σ（カテゴリの重みの合計 × 0〜1 に正規化した値）を 10 進数で計算し、
 * 最後に小数 2 桁へ HALF_UP で丸める。正規化は、価値 (v−1)/9、Kano は MUST_BE 1・ONE_DIMENSIONAL 0.75・ATTRACTIVE 0.5・
 * INDIFFERENT 0.25・REVERSE 0、リスクは LOW 1・MEDIUM 0.5・HIGH 0、コストは「同じ単位の中での実装コストの最小値 ÷ 自分の実装
 * コスト」。スコアは 0〜100（BR-PR-02）。優先順位はスコアの降順に 1 から付け、同点は同じ順位にする（D6、1, 2, 2, 4）。結果の並び順は
 * 契約にしないため、要求項目 ID で結果を引いて確かめる。
 */
@Tag("small")
@DisplayName("優先順位の計算の単体テスト（UC-PR-008 制約1、BR-PR-02）")
class PriorityCalculatorTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final LocalDateTime DEFINED_AT = LocalDateTime.of(2026, 12, 16, 10, 30);

  private static final SnowflakeId ITEM_A = SnowflakeId.of(5001L);
  private static final SnowflakeId ITEM_B = SnowflakeId.of(5002L);
  private static final SnowflakeId ITEM_C = SnowflakeId.of(5003L);
  private static final SnowflakeId ITEM_D = SnowflakeId.of(5004L);

  private long nextItemId = 9201L;

  private EvaluationCriterionItem item(EvaluationCategory category, String name, String weight) {
    return EvaluationCriterionItem.define(
        SnowflakeId.of(nextItemId++), category, name, new BigDecimal(weight));
  }

  private EvaluationCriteria criteria(List<EvaluationCriterionItem> items) {
    return EvaluationCriteria.define(
        SnowflakeId.of(9100L), PRODUCT_ID, items, null, ACTOR_ID, DEFINED_AT);
  }

  /** 各カテゴリに評価項目が 1 つずつの評価基準。 */
  private EvaluationCriteria criteria(String value, String kano, String risk, String cost) {
    return criteria(
        List.of(
            item(EvaluationCategory.VALUE, "顧客価値", value),
            item(EvaluationCategory.KANO, "Kano分類", kano),
            item(EvaluationCategory.RISK, "技術リスク", risk),
            item(EvaluationCategory.COST, "開発コスト", cost)));
  }

  private static PriorityCalculationInput input(
      SnowflakeId backlogItemId,
      int valueScore,
      KanoCategory kano,
      RiskLevel risk,
      int implementationCost,
      CostUnit unit) {
    return new PriorityCalculationInput(
        backlogItemId, valueScore, kano, risk, implementationCost, unit);
  }

  /** 価値・Kano・リスクが最低（すべて 0 に正規化される）の要求項目。 */
  private static PriorityCalculationInput worst(SnowflakeId backlogItemId, int implementationCost) {
    return input(
        backlogItemId, 1, KanoCategory.REVERSE, RiskLevel.HIGH, implementationCost, CostUnit.STORY_POINT);
  }

  private static Map<SnowflakeId, CalculatedPriority> byItem(List<CalculatedPriority> results) {
    return results.stream()
        .collect(Collectors.toMap(CalculatedPriority::backlogItemId, result -> result));
  }

  private static BigDecimal scoreOf(List<CalculatedPriority> results, SnowflakeId backlogItemId) {
    return byItem(results).get(backlogItemId).score();
  }

  @Nested
  @DisplayName("重みに基づくスコア（制約1、D5）")
  class Score {

    @Test
    @DisplayName("重みが価値40・Kano20・リスク20・コスト20のとき、最良の要求項目（価値10・MUST_BE・LOW・最小コスト）は100.00、最低の要求項目（価値1・REVERSE・HIGH・最小の4倍のコスト）は5.00になる（計画 C4 の例）")
    void shouldCalculatePlannedExample() {
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria("40", "20", "20", "20"),
              List.of(
                  input(ITEM_A, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1, CostUnit.STORY_POINT),
                  worst(ITEM_B, 4)));

      assertThat(results).hasSize(2);
      assertThat(scoreOf(results, ITEM_A)).isEqualByComparingTo("100.00");
      assertThat(scoreOf(results, ITEM_B)).isEqualByComparingTo("5.00");
    }

    @Test
    @DisplayName("スコアは小数2桁で返す（BR-PR-02、D5）")
    void shouldReturnScoreWithTwoFractionDigits() {
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria("40", "20", "20", "20"),
              List.of(
                  input(ITEM_A, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1, CostUnit.STORY_POINT)));

      assertThat(scoreOf(results, ITEM_A).scale()).isEqualTo(2);
    }

    @Test
    @DisplayName("同じカテゴリに評価項目が複数あるとき、そのカテゴリの重みの合計を使う（最初の項目の重みだけを使わない）")
    void shouldSumWeightsInSameCategory() {
      EvaluationCriteria criteria =
          criteria(
              List.of(
                  item(EvaluationCategory.VALUE, "顧客価値", "30"),
                  item(EvaluationCategory.VALUE, "事業価値", "10"),
                  item(EvaluationCategory.KANO, "Kano分類", "20"),
                  item(EvaluationCategory.RISK, "技術リスク", "20"),
                  item(EvaluationCategory.COST, "開発コスト", "20")));
      // 価値だけが最良（1）、Kano・リスクは 0、コストは単独のため 1 → 40 + 20 = 60.00
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria,
              List.of(
                  input(ITEM_A, 10, KanoCategory.REVERSE, RiskLevel.HIGH, 3, CostUnit.PERSON_DAY)));

      assertThat(scoreOf(results, ITEM_A)).isEqualByComparingTo("60.00");
    }

    @Test
    @DisplayName("重みを変えると順位が入れ替わる（価値重視では価値の高い項目、コスト重視ではコストの低い項目が1位）")
    void shouldFollowWeights() {
      // A は価値が高くコストも高い、B は価値が低くコストも低い
      List<PriorityCalculationInput> inputs =
          List.of(
              input(ITEM_A, 10, KanoCategory.INDIFFERENT, RiskLevel.MEDIUM, 8, CostUnit.STORY_POINT),
              input(ITEM_B, 2, KanoCategory.INDIFFERENT, RiskLevel.MEDIUM, 1, CostUnit.STORY_POINT));

      Map<SnowflakeId, CalculatedPriority> valueHeavy =
          byItem(PriorityCalculator.calculate(criteria("70", "10", "10", "10"), inputs));
      Map<SnowflakeId, CalculatedPriority> costHeavy =
          byItem(PriorityCalculator.calculate(criteria("10", "10", "10", "70"), inputs));

      assertThat(valueHeavy.get(ITEM_A).priority()).isEqualTo(1);
      assertThat(valueHeavy.get(ITEM_B).priority()).isEqualTo(2);
      assertThat(costHeavy.get(ITEM_A).priority()).isEqualTo(2);
      assertThat(costHeavy.get(ITEM_B).priority()).isEqualTo(1);
    }

    @ParameterizedTest(name = "価値スコア {0} → {1}")
    @CsvSource({"1, 25.00", "4, 33.33", "10, 50.00"})
    @DisplayName("価値スコアは (v−1)/9 で 0〜1 に正規化する（重み各25、Kano・リスクは0、コストは単独で1）")
    void shouldNormalizeValueScore(int valueScore, String expected) {
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria("25", "25", "25", "25"),
              List.of(
                  input(
                      ITEM_A,
                      valueScore,
                      KanoCategory.REVERSE,
                      RiskLevel.HIGH,
                      5,
                      CostUnit.STORY_POINT)));

      assertThat(scoreOf(results, ITEM_A)).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
      "MUST_BE, 50.00",
      "ONE_DIMENSIONAL, 43.75",
      "ATTRACTIVE, 37.50",
      "INDIFFERENT, 31.25",
      "REVERSE, 25.00"
    })
    @DisplayName("KanoはMUST_BE 1・ONE_DIMENSIONAL 0.75・ATTRACTIVE 0.5・INDIFFERENT 0.25・REVERSE 0に正規化する（重み各25、価値・リスクは0、コストは単独で1）")
    void shouldNormalizeKanoCategory(KanoCategory kano, String expected) {
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria("25", "25", "25", "25"),
              List.of(input(ITEM_A, 1, kano, RiskLevel.HIGH, 5, CostUnit.STORY_POINT)));

      assertThat(scoreOf(results, ITEM_A)).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({"LOW, 50.00", "MEDIUM, 37.50", "HIGH, 25.00"})
    @DisplayName("リスクはLOW 1・MEDIUM 0.5・HIGH 0に正規化する（重み各25、価値・Kanoは0、コストは単独で1）")
    void shouldNormalizeRiskLevel(RiskLevel risk, String expected) {
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria("25", "25", "25", "25"),
              List.of(input(ITEM_A, 1, KanoCategory.REVERSE, risk, 5, CostUnit.STORY_POINT)));

      assertThat(scoreOf(results, ITEM_A)).isEqualByComparingTo(expected);
    }

    @Test
    @DisplayName("コストは同じ単位の中で相対化し、単位の違う実装コストとは比べない（人日2・SP8・SP4 → 1・0.5・1）")
    void shouldNormalizeCostWithinSameUnit() {
      // 重み各25、価値・Kano・リスクは 0 のため、スコアはコストの正規化値 × 25
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria("25", "25", "25", "25"),
              List.of(
                  input(ITEM_A, 1, KanoCategory.REVERSE, RiskLevel.HIGH, 2, CostUnit.PERSON_DAY),
                  worst(ITEM_B, 8),
                  worst(ITEM_C, 4)));

      assertThat(scoreOf(results, ITEM_A)).isEqualByComparingTo("25.00");
      assertThat(scoreOf(results, ITEM_B)).isEqualByComparingTo("12.50");
      assertThat(scoreOf(results, ITEM_C)).isEqualByComparingTo("25.00");
    }

    @Test
    @DisplayName("丸めは最後の1回だけで、小数2桁へHALF_UPで丸める（0.125 → 0.13。HALF_EVENなら0.12）")
    void shouldRoundHalfUp() {
      // コストの重み 1、正規化値 1/8 = 0.125。価値・Kano・リスクは 0
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria("49", "25", "25", "1"), List.of(worst(ITEM_A, 1), worst(ITEM_B, 8)));

      assertThat(scoreOf(results, ITEM_B)).isEqualByComparingTo("0.13");
    }

    @Test
    @DisplayName("スコアは0〜100の範囲に収まる（BR-PR-02）")
    void shouldKeepScoreWithinRange() {
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(
              criteria("40", "20", "20", "20"),
              List.of(
                  input(ITEM_A, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1, CostUnit.STORY_POINT),
                  worst(ITEM_B, Integer.MAX_VALUE),
                  input(ITEM_C, 5, KanoCategory.ATTRACTIVE, RiskLevel.MEDIUM, 3, CostUnit.PERSON_DAY)));

      assertThat(results)
          .extracting(CalculatedPriority::score)
          .allSatisfy(
              score ->
                  assertThat(score)
                      .isGreaterThanOrEqualTo(BigDecimal.ZERO)
                      .isLessThanOrEqualTo(new BigDecimal("100")));
    }
  }

  @Nested
  @DisplayName("優先順位（INF-PR-02 #7、D6）")
  class Priority {

    @Test
    @DisplayName("スコアの降順に1から順位を付け、同点は同じ順位にし、次の順位は同点の数だけ飛ばす（1, 2, 2, 4）")
    void shouldRankByScoreDescendingWithTies() {
      // 重み各25。A: 価値10・MUST_BE・LOW・コスト1 → 100.00
      // B と C: 価値1・REVERSE・HIGH・コスト2 → 12.50（同点）
      // D: 価値1・REVERSE・HIGH・コスト4 → 6.25
      List<CalculatedPriority> inputsInMixedOrder =
          PriorityCalculator.calculate(
              criteria("25", "25", "25", "25"),
              List.of(
                  worst(ITEM_D, 4),
                  worst(ITEM_B, 2),
                  input(ITEM_A, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1, CostUnit.STORY_POINT),
                  worst(ITEM_C, 2)));

      Map<SnowflakeId, CalculatedPriority> results = byItem(inputsInMixedOrder);
      assertThat(results.get(ITEM_A).priority()).isEqualTo(1);
      assertThat(results.get(ITEM_B).priority()).isEqualTo(2);
      assertThat(results.get(ITEM_C).priority()).isEqualTo(2);
      assertThat(results.get(ITEM_D).priority()).isEqualTo(4);
    }

    @Test
    @DisplayName("要求項目が1つのとき、優先順位は1になる（0から始めない）")
    void shouldStartFromOne() {
      List<CalculatedPriority> results =
          PriorityCalculator.calculate(criteria("40", "20", "20", "20"), List.of(worst(ITEM_A, 1)));

      assertThat(byItem(results).get(ITEM_A).priority()).isEqualTo(1);
    }
  }

  @Test
  @DisplayName("入力の要求項目ごとに結果を1つだけ返し、入力にない要求項目の結果を作らない")
  void shouldReturnOneResultPerInput() {
    List<PriorityCalculationInput> inputs = new ArrayList<>();
    inputs.add(worst(ITEM_A, 1));
    inputs.add(worst(ITEM_B, 2));
    inputs.add(worst(ITEM_C, 3));

    List<CalculatedPriority> results =
        PriorityCalculator.calculate(criteria("40", "20", "20", "20"), inputs);

    assertThat(results)
        .extracting(CalculatedPriority::backlogItemId)
        .containsExactlyInAnyOrder(ITEM_A, ITEM_B, ITEM_C);
  }

  @Test
  @DisplayName("要求項目がないとき、空の結果を返す（D14）")
  void shouldReturnEmptyForNoInputs() {
    assertThat(PriorityCalculator.calculate(criteria("40", "20", "20", "20"), List.of())).isEmpty();
  }
}
