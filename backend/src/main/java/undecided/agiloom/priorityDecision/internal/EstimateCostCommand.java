package undecided.agiloom.priorityDecision.internal;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * コスト見積りコマンド（UC-PR-007）。
 *
 * @param backlogItemId 見積もる要求項目（バックログアイテム）の ID
 * @param implementationCost 実装コスト
 * @param maintenanceCost 維持コスト（任意）
 * @param costUnit コストの単位
 * @param actorEmployeeId 見積もりを操作した従業員の ID（要求項目の所属チームの開発者であることを検証する）
 */
record EstimateCostCommand(
    SnowflakeId backlogItemId,
    int implementationCost,
    @Nullable Integer maintenanceCost,
    CostUnit costUnit,
    SnowflakeId actorEmployeeId) {}
