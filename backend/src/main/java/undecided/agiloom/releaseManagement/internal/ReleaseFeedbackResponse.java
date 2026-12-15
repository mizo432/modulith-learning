package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.agiloom.releaseManagement.spi.FeedbackStatus;

/**
 * フィードバック（INF-AD-07）の API の応答。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id フィードバックの ID
 * @param releasePlanId 関連付けたリリース計画の ID
 * @param userName 利用者名
 * @param content フィードバック内容
 * @param category 分類（未入力なら null）
 * @param importance 重要度（未入力なら null）
 * @param status 状態（コード値）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record ReleaseFeedbackResponse(
    String id,
    String releasePlanId,
    String userName,
    String content,
    @Nullable String category,
    @Nullable String importance,
    FeedbackStatus status,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static ReleaseFeedbackResponse from(Feedback feedback) {
    return new ReleaseFeedbackResponse(
        ResponseIds.of(feedback.getId()),
        ResponseIds.of(feedback.getReleasePlanId()),
        feedback.getUserName(),
        feedback.getContent(),
        feedback.getCategory(),
        feedback.getImportance(),
        feedback.getStatus(),
        feedback.getCreatedAt(),
        feedback.getUpdatedAt());
  }
}
