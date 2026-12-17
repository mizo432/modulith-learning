package undecided.agiloom.priorityDecision.internal;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostUnit;

/**
 * コスト見積り（INF-PR-05）の API の応答（UC-PR-007 コストを見積もる）。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id コスト見積りの ID
 * @param backlogItemId 見積もった要求項目（バックログアイテム）の ID
 * @param implementationCost 実装コスト
 * @param maintenanceCost 維持コスト（未入力なら null）
 * @param costUnit コストの単位（コード値）
 * @param estimatedBy 見積もり者（従業員の ID）
 * @param estimatedAt 見積もり日時
 */
record CostEstimateResponse(
    String id,
    String backlogItemId,
    int implementationCost,
    @Nullable Integer maintenanceCost,
    CostUnit costUnit,
    String estimatedBy,
    LocalDateTime estimatedAt) {

  static CostEstimateResponse from(CostEstimate estimate) {
    return new CostEstimateResponse(
        ResponseIds.of(estimate.getId()),
        ResponseIds.of(estimate.getBacklogItemId()),
        estimate.getImplementationCost(),
        estimate.getMaintenanceCost(),
        estimate.getCostUnit(),
        ResponseIds.of(estimate.getEstimatedBy()),
        estimate.getEstimatedAt());
  }
}
