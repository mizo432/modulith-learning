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
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewEnded;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review 終了コマンドサービス（UC-SR-013）。
 *
 * <p>開催中の Sprint Review を完了にし、EVT-SR-013（{@link SprintReviewEnded}）を発行する。終了できるのは対象 Sprint の
 * チームの PO または SM のみ（制約1）。終了の事前条件は状態遷移の妥当性だけで、フィードバックの記録状況や決定事項の有無では
 * 拒否しない（代替フロー2a「そのまま終了」）。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）。権限のない操作者に Review の
 * 状態を明かさない。
 */
@Service
@Transactional
class EndSprintReviewCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  EndSprintReviewCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Sprint Review を終了する。
   *
   * @param command 終了する Sprint と操作者
   * @return 終了した Sprint Review の ID
   * @throws EntityNotFoundException Sprint Review が開始されていない、または対象 Sprint が存在しない場合
   * @throws SprintReviewPermissionDeniedException 操作者が対象チームの PO・SM でない場合
   * @throws IllegalStateException Sprint Review が開催中でない場合
   */
  public SnowflakeId execute(EndSprintReviewCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    SprintReviewCommandSupport.requireProductOwnerOrScrumMaster(
        scrumTeamRoleCheck, target.scrumTeamId(), actorEmployeeId, "end a Sprint Review");

    LocalDateTime now = LocalDateTime.now(clock);
    review.end(now);
    SprintReview saved = sprintReviewRepository.save(review);

    eventPublisher.publishEvent(
        new SprintReviewEnded(saved.getId(), saved.getSprintId(), actorEmployeeId, now));
    return saved.getId();
  }
}
