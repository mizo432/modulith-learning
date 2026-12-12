package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecisionRecorded;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Reviewの決定事項記録コマンドサービス（UC-SR-012）。
 *
 * <p>開催中の Sprint Review に Review決定事項（INF-SR-08）とその継続確認事項（INF-SR-09）を記録し、EVT-SR-012
 * （{@link ReviewDecisionRecorded}）を発行する。記録できるのは、対象 Sprint のチームの PO・SM（ACT-02・ACT-03）だけ。
 * 1 回の記録で決定事項を 1 件保存し、複数の決定事項は記録を繰り返して順に追加する（代替フロー2a）。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ 入力の検証（400）。
 * 権限のない操作者に Review の状態を明かさず、状態が不整合なら入力の検証はしない。
 */
@Service
@Transactional
class RecordReviewDecisionCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewDecisionRepository reviewDecisionRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  RecordReviewDecisionCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewDecisionRepository reviewDecisionRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewDecisionRepository = reviewDecisionRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 決定事項を記録する。
   *
   * @param command 記録内容
   * @return 記録した決定事項の ID
   * @throws EntityNotFoundException Sprint Review が開始されていない、または対象 Sprint が存在しない場合
   * @throws SprintReviewPermissionDeniedException 操作者がチームの PO・SM でない場合
   * @throws IllegalStateException Sprint Review が開催中でない場合
   * @throws IllegalArgumentException 決定事項・決定理由・確認事項が空白、または担当者が最大文字数を超える場合
   */
  public SnowflakeId execute(RecordReviewDecisionCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    SprintReviewCommandSupport.requireProductOwnerOrScrumMaster(
        scrumTeamRoleCheck, target.scrumTeamId(), actorEmployeeId, "record Review decisions");
    review.requireDecisionRecordable();

    LocalDateTime now = LocalDateTime.now(clock);
    List<ReviewAction> actions =
        command.actions().stream()
            .map(
                action ->
                    ReviewAction.create(
                        snowflakeIdGenerator.nextIdValue(),
                        review.getId(),
                        action.content(),
                        action.assignee(),
                        action.dueDate(),
                        now))
            .toList();
    ReviewDecision saved =
        reviewDecisionRepository.save(
            ReviewDecision.record(
                snowflakeIdGenerator.nextIdValue(),
                review.getId(),
                command.decision(),
                command.reason(),
                command.discussion(),
                actions,
                actorEmployeeId,
                now));

    eventPublisher.publishEvent(
        new ReviewDecisionRecorded(
            saved.getId(),
            saved.getSprintReviewId(),
            review.getSprintId(),
            saved.getDecision(),
            saved.getReason(),
            saved.getDiscussion(),
            saved.getActions().stream()
                .map(
                    action ->
                        new ReviewDecisionRecorded.Action(
                            action.getId(),
                            action.getContent(),
                            action.getAssignee(),
                            action.getDueDate()))
                .toList(),
            saved.getRecordedBy(),
            saved.getRecordedAt()));
    return saved.getId();
  }
}
