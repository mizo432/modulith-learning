package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.util.Objects;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Review のコマンドサービスが共通に使う、対象の取得と権限の検査。 */
final class SprintReviewCommandSupport {

  private SprintReviewCommandSupport() {}

  /**
   * 対象 Sprint を返す。
   *
   * @throws EntityNotFoundException 対象 Sprint が存在しない（論理削除済みを含む）場合
   */
  static ReviewTargetSprint requireTargetSprint(
      ReviewTargetSprintQuery reviewTargetSprintQuery, SnowflakeId sprintId) {
    return reviewTargetSprintQuery
        .findById(sprintId)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
  }

  /**
   * 対象 Sprint の Sprint Review を返す。
   *
   * @throws EntityNotFoundException Sprint Review が開始されていない場合
   */
  static SprintReview requireSprintReview(
      SprintReviewRepository sprintReviewRepository, SnowflakeId sprintId) {
    return sprintReviewRepository
        .findBySprintId(sprintId)
        .orElseThrow(
            () ->
                new EntityNotFoundException(
                    "Sprint Review not found for sprint: " + sprintId.value()));
  }

  /**
   * 対象の Sprint Review に属するフィードバックを返す。
   *
   * @throws EntityNotFoundException フィードバックが存在しない、または対象の Sprint Review に属さない場合
   */
  static ReviewFeedback requireFeedbackOf(
      ReviewFeedbackRepository reviewFeedbackRepository,
      SprintReview review,
      SnowflakeId feedbackId) {
    return reviewFeedbackRepository
        .findById(feedbackId)
        // 別の Sprint Review のフィードバックは、存在を明かさず見つからないものとして扱う
        .filter(feedback -> Objects.equals(feedback.getSprintReviewId(), review.getId()))
        .orElseThrow(
            () ->
                new EntityNotFoundException(
                    "Review feedback not found in the Sprint Review: " + feedbackId.value()));
  }

  /**
   * 操作者が対象チームの PO または SM であることを検査する。
   *
   * @param operation メッセージに含める操作（例: {@code "start a Sprint Review"}）
   * @throws SprintReviewPermissionDeniedException PO・SM でない場合
   */
  static void requireProductOwnerOrScrumMaster(
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeId scrumTeamId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!scrumTeamRoleCheck.isProductOwnerOrScrumMaster(scrumTeamId, actorEmployeeId)) {
      throw new SprintReviewPermissionDeniedException(
          "Only the Product Owner or Scrum Master of the team can "
              + operation
              + ": employee "
              + actorEmployeeId.value());
    }
  }

  /**
   * 操作者が対象チームの PO であることを検査する。
   *
   * @param operation メッセージに含める操作（例: {@code "classify feedback"}）
   * @throws SprintReviewPermissionDeniedException PO でない場合
   */
  static void requireProductOwner(
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeId scrumTeamId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!scrumTeamRoleCheck.isProductOwner(scrumTeamId, actorEmployeeId)) {
      throw new SprintReviewPermissionDeniedException(
          "Only the Product Owner of the team can "
              + operation
              + ": employee "
              + actorEmployeeId.value());
    }
  }

  /**
   * 操作者が対象チームのメンバー（PO・SM・開発者）であることを検査する。
   *
   * @param operation メッセージに含める操作（例: {@code "prepare a Sprint Review"}）
   * @throws SprintReviewPermissionDeniedException チームのメンバーでない場合
   */
  static void requireTeamMember(
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeId scrumTeamId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!scrumTeamRoleCheck.isTeamMember(scrumTeamId, actorEmployeeId)) {
      throw new SprintReviewPermissionDeniedException(
          "Only a member of the team can "
              + operation
              + ": employee "
              + actorEmployeeId.value());
    }
  }
}
