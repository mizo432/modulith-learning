package undecided.agiloom.outcomeAdaptation.internal;

import static undecided.agiloom.outcomeAdaptation.internal.SprintReviewResponse.idString;

import java.time.LocalDateTime;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;

/**
 * 既存の Epic・Feature・Story の変更記録のレスポンス（UC-SR-011 基本フロー8・9）。ID は JavaScript の Number 精度対策のため
 * 文字列で返す。
 *
 * @param id 変更記録の ID
 * @param feedbackId 変更の根拠のフィードバックの ID
 * @param itemType 対象の種別のコード値
 * @param itemId 対象の ID
 * @param changeContent 変更内容
 * @param changedBy 変更した従業員の ID
 * @param changedAt 変更日時
 */
record ExistingStoryChangeResponse(
    String id,
    String feedbackId,
    ReviewFeedbackRelatedItemType itemType,
    String itemId,
    String changeContent,
    String changedBy,
    LocalDateTime changedAt) {

  static ExistingStoryChangeResponse from(ExistingStoryChange change) {
    return new ExistingStoryChangeResponse(
        idString(change.getId()),
        idString(change.getFeedbackId()),
        change.getItem().itemType(),
        idString(change.getItem().itemId()),
        change.getChangeContent(),
        idString(change.getChangedBy()),
        change.getChangedAt());
  }
}
