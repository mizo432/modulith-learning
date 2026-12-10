package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStarted;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Sprint Review 開始コマンドサービス（UC-SR-001）。
 *
 * <p>終了済みの Sprint に Sprint Review（INF-SR-01）を準備中で作成し、EVT-SR-001（{@link
 * SprintReviewStarted}）を発行する。開始できるのは対象 Sprint のチームの PO または SM のみで、
 * 1 つの Sprint に作成できる Sprint Review は 1 つだけ。
 */
@Service
@Transactional
class StartSprintReviewCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StartSprintReviewCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Sprint Review を開始する。
   *
   * @param command 開始内容
   * @return 開始した Sprint Review の ID
   * @throws EntityNotFoundException 対象 Sprint が存在しない（論理削除済みを含む）場合
   * @throws SprintReviewPermissionDeniedException 操作者が対象チームの PO または SM でない場合
   * @throws IllegalStateException 対象 Sprint が終了していない、または Sprint Review が作成済みの場合
   */
  public SnowflakeId execute(StartSprintReviewCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    ReviewTargetSprint target =
        reviewTargetSprintQuery
            .findById(sprintId)
            .orElseThrow(
                () -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    if (!scrumTeamRoleCheck.isProductOwnerOrScrumMaster(target.scrumTeamId(), actorEmployeeId)) {
      throw new SprintReviewPermissionDeniedException(
          "Only the Product Owner or Scrum Master of the team can start a Sprint Review: employee "
              + actorEmployeeId.value());
    }
    if (!target.ended()) {
      throw new IllegalStateException(
          "Sprint Review can only be started for an ended sprint: " + sprintId.value());
    }
    if (sprintReviewRepository.existsBySprintId(sprintId)) {
      throw new IllegalStateException(
          "Sprint Review is already started for sprint: " + sprintId.value());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    SprintReview saved =
        sprintReviewRepository.save(
            SprintReview.start(
                snowflakeIdGenerator.nextIdValue(), sprintId, now.toLocalDate(), now));

    eventPublisher.publishEvent(
        new SprintReviewStarted(saved.getId(), saved.getSprintId(), actorEmployeeId, now));
    return saved.getId();
  }
}
