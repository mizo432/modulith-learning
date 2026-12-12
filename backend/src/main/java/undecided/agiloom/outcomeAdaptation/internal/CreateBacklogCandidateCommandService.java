package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateCreated;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * バックログ候補作成コマンドサービス（UC-SR-010）。
 *
 * <p>対応方針が ADD_BACKLOG のフィードバック（前置条件2）から、Story・Feature・Epic のバックログ候補（INF-SR-07）を作成し、
 * EVT-SR-010（{@link BacklogCandidateCreated}）を発行する。作成できるのは対象 Sprint のチームの PO（ACT-02）だけ（制約3）。
 * 候補は outcomeAdaptation の中に保存し、requirementBacklog のバックログには登録しない。フィードバックの対応方針（UC-SR-009
 * の所有物）は変更しない。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ フィードバックの存在と所属（404）→ 対応方針
 * （409）→ 入力の検証（400）（設計判断D6）。権限のない操作者にフィードバックの有無を明かさない。
 */
@Service
@Transactional
class CreateBacklogCandidateCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewFeedbackRepository reviewFeedbackRepository;
  private final ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  private final BacklogCandidateRepository backlogCandidateRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  CreateBacklogCandidateCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewFeedbackRepository reviewFeedbackRepository,
      ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository,
      BacklogCandidateRepository backlogCandidateRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewFeedbackRepository = reviewFeedbackRepository;
    this.reviewFeedbackDispositionRepository = reviewFeedbackDispositionRepository;
    this.backlogCandidateRepository = backlogCandidateRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * フィードバックからバックログ候補を作成する。
   *
   * @param command 作成内容
   * @return 作成したバックログ候補の ID
   * @throws EntityNotFoundException Sprint Review が開始されていない、対象 Sprint が存在しない、またはフィードバックが存在しないか
   *     対象の Sprint Review に属さない場合
   * @throws SprintReviewPermissionDeniedException 操作者がチームの PO でない場合
   * @throws IllegalStateException フィードバックの対応方針が未決定、または ADD_BACKLOG でない場合
   * @throws IllegalArgumentException タイトルが空白か最大文字数を超える、または優先順位が下限を下回る場合
   */
  public SnowflakeId execute(CreateBacklogCandidateCommand command) {
    SnowflakeId sprintId = command.sprintId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    SprintReviewCommandSupport.requireProductOwner(
        scrumTeamRoleCheck,
        target.scrumTeamId(),
        command.actorEmployeeId(),
        "create a backlog candidate");
    ReviewFeedback feedback =
        SprintReviewCommandSupport.requireFeedbackOf(
            reviewFeedbackRepository, review, command.feedbackId());
    requireAddBacklogDisposition(feedback);

    BacklogCandidate candidate =
        BacklogCandidate.create(
            snowflakeIdGenerator.nextIdValue(),
            feedback.getId(),
            command.type(),
            command.title(),
            command.description(),
            command.priority(),
            LocalDateTime.now(clock));
    BacklogCandidate saved = backlogCandidateRepository.save(candidate);

    eventPublisher.publishEvent(
        new BacklogCandidateCreated(
            saved.getId(),
            saved.getFeedbackId(),
            review.getId(),
            review.getSprintId(),
            saved.getType(),
            saved.getTitle(),
            saved.getDescription(),
            saved.getPriority(),
            saved.getCreatedAt()));
    return saved.getId();
  }

  /**
   * フィードバックの対応方針が ADD_BACKLOG であることを検査する（前置条件2）。
   *
   * @throws IllegalStateException 対応方針が未決定、または ADD_BACKLOG でない場合
   */
  private void requireAddBacklogDisposition(ReviewFeedback feedback) {
    ReviewFeedbackDispositionType disposition =
        reviewFeedbackDispositionRepository
            .findByFeedbackId(feedback.getId())
            .map(ReviewFeedbackDisposition::getDisposition)
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Review feedback disposition is not decided: feedback "
                            + feedback.getId().value()));
    if (disposition != ReviewFeedbackDispositionType.ADD_BACKLOG) {
      throw new IllegalStateException(
          "Backlog candidate can be created only from feedback decided as ADD_BACKLOG: feedback "
              + feedback.getId().value()
              + " is "
              + disposition);
    }
  }
}
