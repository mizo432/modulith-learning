package undecided.agiloom.outcomeAdaptation.internal;

import static undecided.agiloom.outcomeAdaptation.internal.SprintReviewResponse.idString;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;

/**
 * フィードバック対応方針のレスポンス（UC-SR-009 基本フロー9・10、INF-SR-06）。ID は JavaScript の Number 精度対策のため文字列で
 * 返す。
 *
 * @param id 対応方針の ID
 * @param feedbackId フィードバックの ID
 * @param disposition 対応方針のコード値
 * @param reason 判断理由
 * @param confirmationTarget 確認対象者（NEED_INFO でなければ null）
 * @param confirmationItems 確認事項（NEED_INFO でなければ null）
 * @param decidedBy 判断した従業員の ID
 * @param createdAt 作成日時
 * @param updatedAt 更新日時（決め直していなければ null）
 */
record ReviewFeedbackDispositionResponse(
    String id,
    String feedbackId,
    ReviewFeedbackDispositionType disposition,
    String reason,
    @Nullable String confirmationTarget,
    @Nullable String confirmationItems,
    String decidedBy,
    LocalDateTime createdAt,
    @Nullable LocalDateTime updatedAt) {

  static ReviewFeedbackDispositionResponse from(ReviewFeedbackDisposition disposition) {
    return new ReviewFeedbackDispositionResponse(
        idString(disposition.getId()),
        idString(disposition.getFeedbackId()),
        disposition.getDisposition(),
        disposition.getReason(),
        disposition.getConfirmationTarget(),
        disposition.getConfirmationItems(),
        idString(disposition.getDecidedBy()),
        disposition.getCreatedAt(),
        disposition.getUpdatedAt());
  }
}
