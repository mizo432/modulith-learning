package undecided.agiloom.priorityDecision.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-PR-006「コストが見積もられた」（UC-PR-007 後置条件、基本フロー5 の完了後に発行する）。
 *
 * <p>EVT-PR-006 のペイロード（costId・requirementId・implementationCost・maintenanceCost・estimatedBy・estimatedAt）を持つ。要求項目は
 * システムではバックログアイテムのため、requirementId は {@code backlogItemId} とする（docs/plans/issue-1022-plan.md M8）。単位が
 * ないと受け取る側でコストの整数の意味が定まらないため、{@code costUnit} も持つ（M5）。今回は受信側を作らない。
 *
 * @param costId 見積もったコスト見積りの ID
 * @param backlogItemId 見積もった要求項目（バックログアイテム）の ID
 * @param implementationCost 実装コスト
 * @param maintenanceCost 維持コスト（任意）
 * @param costUnit コストの単位
 * @param estimatedBy 見積もった従業員の ID（開発者）
 * @param estimatedAt 見積もり日時
 */
public record CostEstimated(
    SnowflakeId costId,
    SnowflakeId backlogItemId,
    int implementationCost,
    @Nullable Integer maintenanceCost,
    CostUnit costUnit,
    SnowflakeId estimatedBy,
    LocalDateTime estimatedAt) {}
