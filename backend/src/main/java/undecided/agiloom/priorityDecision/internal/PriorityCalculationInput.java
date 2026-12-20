package undecided.agiloom.priorityDecision.internal;

import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位の計算に使う、1 つの要求項目の評価（UC-PR-008 基本フロー3）。価値・Kano・リスク・コストの 4 つの評価がそろった要求項目
 * だけを計算するため、すべて必須（docs/plans/issue-1023-plan.md M4）。
 *
 * @param backlogItemId 要求項目（バックログアイテム）の ID
 * @param valueScore 価値スコア（INF-PR-02）
 * @param kanoCategory Kano カテゴリ（INF-PR-03）
 * @param riskLevel リスクレベル（INF-PR-04）
 * @param implementationCost 実装コスト（INF-PR-05）
 * @param costUnit 実装コストの単位（INF-PR-05）
 */
record PriorityCalculationInput(
    SnowflakeId backlogItemId,
    int valueScore,
    KanoCategory kanoCategory,
    RiskLevel riskLevel,
    int implementationCost,
    CostUnit costUnit) {}
