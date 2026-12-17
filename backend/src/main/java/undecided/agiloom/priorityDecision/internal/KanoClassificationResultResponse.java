package undecided.agiloom.priorityDecision.internal;

import java.time.LocalDateTime;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;

/**
 * Kano 分類結果（INF-PR-03）の API の応答（UC-PR-005 Kano分類を行う）。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id Kano 分類結果の ID
 * @param backlogItemId 分類した要求項目（バックログアイテム）の ID
 * @param kanoCategory Kano カテゴリ（コード値）
 * @param evaluatedBy 評価者（従業員の ID）
 * @param evaluatedAt 評価日時
 */
record KanoClassificationResultResponse(
    String id,
    String backlogItemId,
    KanoCategory kanoCategory,
    String evaluatedBy,
    LocalDateTime evaluatedAt) {

  static KanoClassificationResultResponse from(KanoClassificationResult result) {
    return new KanoClassificationResultResponse(
        ResponseIds.of(result.getId()),
        ResponseIds.of(result.getBacklogItemId()),
        result.getKanoCategory(),
        ResponseIds.of(result.getEvaluatedBy()),
        result.getEvaluatedAt());
  }
}
