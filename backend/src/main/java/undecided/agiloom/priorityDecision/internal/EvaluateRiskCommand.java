package undecided.agiloom.priorityDecision.internal;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リスク評価コマンド（UC-PR-006）。
 *
 * @param backlogItemId 評価する要求項目（バックログアイテム）の ID
 * @param riskLevel リスクレベル
 * @param probability 発生確率（任意）
 * @param impact 影響度（任意）
 * @param actorEmployeeId 評価を操作した従業員の ID（要求項目の所属チームの PO または開発者であることを検証する）
 */
record EvaluateRiskCommand(
    SnowflakeId backlogItemId,
    RiskLevel riskLevel,
    @Nullable BigDecimal probability,
    @Nullable BigDecimal impact,
    SnowflakeId actorEmployeeId) {}
