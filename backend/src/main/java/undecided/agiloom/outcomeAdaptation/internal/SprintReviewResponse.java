package undecided.agiloom.outcomeAdaptation.internal;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;

/**
 * Sprint Review のレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param reviewDate 開催日
 * @param status 状態（コード値）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record SprintReviewResponse(
    String id,
    String sprintId,
    LocalDate reviewDate,
    SprintReviewStatus status,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static SprintReviewResponse from(SprintReview review) {
    return new SprintReviewResponse(
        Objects.requireNonNull(review.getId().value()).toString(),
        Objects.requireNonNull(review.getSprintId().value()).toString(),
        review.getReviewDate(),
        review.getStatus(),
        review.getCreatedAt(),
        review.getUpdatedAt());
  }
}
