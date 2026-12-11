package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRecorded;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * ステークホルダーフィードバック記録コマンドサービス（UC-SR-007）。
 *
 * <p>開催中の Sprint Review に Reviewフィードバック（INF-SR-05）を記録し、EVT-SR-007（{@link ReviewFeedbackRecorded}）
 * を発行する。記録できるのは、対象 Sprint のチームの PO・SM（ACT-02・ACT-03）と、Review 参加者に役割
 * STAKEHOLDER で登録された従業員（ACT-05 ステークホルダー）。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ 入力の照合（400）。
 * 権限のない操作者に Review の状態を明かさず、状態が不整合なら入力の照合はしない。
 */
@Service
@Transactional
class RecordReviewFeedbackCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewFeedbackRepository reviewFeedbackRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  RecordReviewFeedbackCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewFeedbackRepository reviewFeedbackRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewFeedbackRepository = reviewFeedbackRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * フィードバックを記録する。
   *
   * @param command 記録内容
   * @return 記録したフィードバックの ID
   * @throws EntityNotFoundException Sprint Review が開始されていない、または対象 Sprint が存在しない場合
   * @throws SprintReviewPermissionDeniedException 操作者が PO・SM でもステークホルダーの参加者でもない場合
   * @throws IllegalStateException Sprint Review が開催中でない場合
   * @throws IllegalArgumentException 内容・発言者が空白、発言者が最大文字数を超える、または関連が重複する場合
   */
  public SnowflakeId execute(RecordReviewFeedbackCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    requireFeedbackRecorder(review, target.scrumTeamId(), actorEmployeeId);
    review.requireFeedbackRecordable();

    LocalDateTime now = LocalDateTime.now(clock);
    ReviewFeedback saved =
        reviewFeedbackRepository.save(
            ReviewFeedback.record(
                snowflakeIdGenerator.nextIdValue(),
                review.getId(),
                command.content(),
                command.speaker(),
                command.supplement(),
                command.relatedItems(),
                command.attachments(),
                actorEmployeeId,
                now));

    eventPublisher.publishEvent(
        new ReviewFeedbackRecorded(
            saved.getId(),
            saved.getSprintReviewId(),
            review.getSprintId(),
            saved.getContent(),
            saved.getSpeaker(),
            saved.getRelatedItems(),
            actorEmployeeId,
            now));
    return saved.getId();
  }

  /**
   * 操作者がフィードバックを記録できるかを検査する。チームの PO・SM か、Review 参加者に役割 STAKEHOLDER で登録された従業員
   * であれば記録できる。役割は区分値で判定する（ADR-003）。
   *
   * @throws SprintReviewPermissionDeniedException どちらでもない場合
   */
  private void requireFeedbackRecorder(
      SprintReview review, SnowflakeId scrumTeamId, SnowflakeId actorEmployeeId) {
    if (scrumTeamRoleCheck.isProductOwnerOrScrumMaster(scrumTeamId, actorEmployeeId)) {
      return;
    }
    boolean stakeholder =
        review.getParticipants().stream()
            .anyMatch(
                participant ->
                    participant.role() == ReviewParticipantRole.STAKEHOLDER
                        && Objects.equals(participant.employeeId(), actorEmployeeId));
    if (!stakeholder) {
      throw new SprintReviewPermissionDeniedException(
          "Only the Product Owner, Scrum Master or a stakeholder participant can record feedback:"
              + " employee "
              + actorEmployeeId.value());
    }
  }
}
