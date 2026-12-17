package undecided.agiloom.priorityDecision.internal;

import java.time.LocalDateTime;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.PriorityScoreStatus;

/**
 * 優先順位スコア（INF-PR-02）の API の応答（UC-PR-004 価値を評価する）。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id 優先順位スコアの ID
 * @param backlogItemId 評価した要求項目（バックログアイテム）の ID
 * @param valueScore 価値スコア
 * @param status 状態（コード値）
 * @param evaluatedBy 評価者（従業員の ID）
 * @param evaluatedAt 評価日時
 */
record PriorityScoreResponse(
    String id,
    String backlogItemId,
    int valueScore,
    PriorityScoreStatus status,
    String evaluatedBy,
    LocalDateTime evaluatedAt) {

  static PriorityScoreResponse from(PriorityScore score) {
    return new PriorityScoreResponse(
        ResponseIds.of(score.getId()),
        ResponseIds.of(score.getBacklogItemId()),
        score.getValueScore(),
        score.getStatus(),
        ResponseIds.of(score.getEvaluatedBy()),
        score.getEvaluatedAt());
  }
}
