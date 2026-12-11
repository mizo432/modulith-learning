package undecided.agiloom.outcomeAdaptation.internal;

import static undecided.agiloom.outcomeAdaptation.internal.SprintReviewResponse.idString;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackCategory;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;

/**
 * Reviewフィードバックのレスポンス（UC-SR-007 基本フロー9、UC-SR-008 基本フロー2・8）。ID は JavaScript の Number 精度対策のため
 * 文字列で返す。
 *
 * @param id フィードバックの ID
 * @param sprintReviewId Sprint Review の ID
 * @param content 内容
 * @param speaker 発言者
 * @param supplement 補足（未指定なら null）
 * @param relatedItems 関連する Story・Feature・Epic（記録した順、なければ空）
 * @param attachments 添付資料の参照（記録した順、なければ空）
 * @param recordedBy 記録した従業員の ID
 * @param recordedAt 記録日時
 * @param category 分類のコード値（未分類なら null、UC-SR-008）
 * @param classifiedAt 分類日時（未分類なら null）
 */
record ReviewFeedbackResponse(
    String id,
    String sprintReviewId,
    String content,
    String speaker,
    @Nullable String supplement,
    List<RelatedItemResponse> relatedItems,
    List<String> attachments,
    String recordedBy,
    LocalDateTime recordedAt,
    @Nullable ReviewFeedbackCategory category,
    @Nullable LocalDateTime classifiedAt) {

  static ReviewFeedbackResponse from(ReviewFeedback feedback) {
    return new ReviewFeedbackResponse(
        idString(feedback.getId()),
        idString(feedback.getSprintReviewId()),
        feedback.getContent(),
        feedback.getSpeaker(),
        feedback.getSupplement(),
        feedback.getRelatedItems().stream().map(RelatedItemResponse::from).toList(),
        feedback.getAttachments(),
        idString(feedback.getRecordedBy()),
        feedback.getRecordedAt(),
        feedback.getCategory(),
        feedback.getClassifiedAt());
  }

  /**
   * 関連する Story・Feature・Epic。
   *
   * @param type 種別（コード値）
   * @param itemId 関連先の ID
   */
  record RelatedItemResponse(ReviewFeedbackRelatedItemType type, String itemId) {

    static RelatedItemResponse from(ReviewFeedbackRelatedItem item) {
      return new RelatedItemResponse(item.itemType(), idString(item.itemId()));
    }
  }
}
