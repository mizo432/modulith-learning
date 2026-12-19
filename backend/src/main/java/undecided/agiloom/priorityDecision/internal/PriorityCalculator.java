package undecided.agiloom.priorityDecision.internal;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.RiskLevel;

/**
 * 評価基準の重みに基づいて、要求項目の優先順位スコアと優先順位を計算する（UC-PR-008 基本フロー3、制約1）。
 *
 * <p>スコア ＝ Σ（カテゴリの重みの合計 × 0〜1 に正規化した評価）。重みの合計は 100（INF-PR-01、UC-PR-001 制約2）のため、スコアは
 * 0〜100 に収まる（BR-PR-02）。途中は 10 進数で計算し、最後に小数 {@link PriorityScore#CALCULATED_SCORE_FRACTION_DIGITS} 桁へ
 * HALF_UP で丸める。優先順位はスコアの降順に 1 から付け、同点は同じ順位にする（docs/plans/issue-1023-plan.md D5・D6）。
 */
final class PriorityCalculator {

  private static final MathContext PRECISION = MathContext.DECIMAL64;

  private static final BigDecimal VALUE_SCORE_RANGE =
      BigDecimal.valueOf(PriorityScore.VALUE_SCORE_MAX - PriorityScore.VALUE_SCORE_MIN);

  private PriorityCalculator() {}

  /**
   * 要求項目ごとのスコアと優先順位を計算する。
   *
   * @param criteria 計算に使う評価基準
   * @param inputs 計算する要求項目の評価（4 つの評価がそろったもの）
   * @return 入力の要求項目ごとの計算結果（入力の順）
   */
  static List<CalculatedPriority> calculate(
      EvaluationCriteria criteria, List<PriorityCalculationInput> inputs) {
    Map<EvaluationCategory, BigDecimal> weights = weightsByCategory(criteria);
    Map<CostUnit, Integer> minimumCosts = minimumCostsByUnit(inputs);
    List<BigDecimal> scores =
        inputs.stream().map(input -> scoreOf(input, weights, minimumCosts)).toList();
    return IntStream.range(0, inputs.size())
        .mapToObj(
            i ->
                new CalculatedPriority(
                    inputs.get(i).backlogItemId(), scores.get(i), rankOf(scores.get(i), scores)))
        .toList();
  }

  /**
   * カテゴリごとの重みの合計を返す。同じカテゴリに評価項目が複数あれば足し合わせる。評価基準は 4 カテゴリすべてを持つ（UC-PR-001 で
   * 検証済み）。
   */
  private static Map<EvaluationCategory, BigDecimal> weightsByCategory(EvaluationCriteria criteria) {
    Map<EvaluationCategory, BigDecimal> weights = new EnumMap<>(EvaluationCategory.class);
    for (EvaluationCriterionItem item : criteria.getItems()) {
      weights.merge(item.getCategory(), item.getWeight(), BigDecimal::add);
    }
    return weights;
  }

  /** 単位ごとの実装コストの最小値を返す。コストは単位の違う値とは比べない。 */
  private static Map<CostUnit, Integer> minimumCostsByUnit(List<PriorityCalculationInput> inputs) {
    return inputs.stream()
        .collect(
            Collectors.toMap(
                PriorityCalculationInput::costUnit,
                PriorityCalculationInput::implementationCost,
                Math::min,
                () -> new EnumMap<>(CostUnit.class)));
  }

  private static BigDecimal scoreOf(
      PriorityCalculationInput input,
      Map<EvaluationCategory, BigDecimal> weights,
      Map<CostUnit, Integer> minimumCosts) {
    BigDecimal total = BigDecimal.ZERO;
    for (EvaluationCategory category : EvaluationCategory.values()) {
      BigDecimal weight =
          Objects.requireNonNull(weights.get(category), () -> "No weight for category " + category);
      total = total.add(weight.multiply(normalized(category, input, minimumCosts), PRECISION));
    }
    return total.setScale(PriorityScore.CALCULATED_SCORE_FRACTION_DIGITS, RoundingMode.HALF_UP);
  }

  /** カテゴリの評価を 0〜1 に正規化する（1 が優先度を最も高くする評価）。 */
  private static BigDecimal normalized(
      EvaluationCategory category,
      PriorityCalculationInput input,
      Map<CostUnit, Integer> minimumCosts) {
    return switch (category) {
      case VALUE -> normalizedValueScore(input.valueScore());
      case KANO -> normalizedKanoCategory(input.kanoCategory());
      case RISK -> normalizedRiskLevel(input.riskLevel());
      case COST ->
          BigDecimal.valueOf(Objects.requireNonNull(minimumCosts.get(input.costUnit())))
              .divide(BigDecimal.valueOf(input.implementationCost()), PRECISION);
    };
  }

  /** 価値スコアを下限 0・上限 1 に線形に写す。 */
  private static BigDecimal normalizedValueScore(int valueScore) {
    return BigDecimal.valueOf(valueScore - PriorityScore.VALUE_SCORE_MIN)
        .divide(VALUE_SCORE_RANGE, PRECISION);
  }

  /** Kano カテゴリを、満たさないと不満になる品質ほど高く、逆品質を 0 にする。 */
  private static BigDecimal normalizedKanoCategory(KanoCategory kanoCategory) {
    return switch (kanoCategory) {
      case MUST_BE -> BigDecimal.ONE;
      case ONE_DIMENSIONAL -> new BigDecimal("0.75");
      case ATTRACTIVE -> new BigDecimal("0.5");
      case INDIFFERENT -> new BigDecimal("0.25");
      case REVERSE -> BigDecimal.ZERO;
    };
  }

  /** リスクレベルを、リスクが低いほど高くする。 */
  private static BigDecimal normalizedRiskLevel(RiskLevel riskLevel) {
    return switch (riskLevel) {
      case LOW -> BigDecimal.ONE;
      case MEDIUM -> new BigDecimal("0.5");
      case HIGH -> BigDecimal.ZERO;
    };
  }

  /** スコアの降順の順位を返す。自分より高いスコアの数 + 1 のため、同点は同じ順位になり、次の順位は同点の数だけ飛ぶ。 */
  private static int rankOf(BigDecimal score, List<BigDecimal> scores) {
    return PriorityScore.PRIORITY_MIN
        + (int) scores.stream().filter(other -> other.compareTo(score) > 0).count();
  }
}
