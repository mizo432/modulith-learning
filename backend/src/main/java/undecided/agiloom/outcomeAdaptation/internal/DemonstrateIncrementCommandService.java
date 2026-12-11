package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.IncrementDemonstrated;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeam;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeamQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * インクリメントデモコマンドサービス（UC-SR-006）。
 *
 * <p>開催中の Sprint Review で、準備したデモ対象インクリメント（INF-SR-04）に説明・成否・実施結果・失敗の理由・実施日時を記録し、
 * EVT-SR-006（{@link IncrementDemonstrated}）を発行する。記録できるのは対象 Sprint のチームの開発者のみ（関連アクター
 * ACT-04）。複数のインクリメントは 1 件ずつ記録する（代替フロー2a）。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ チームの存在（404）→ 権限（403）→ 状態（409）→
 * デモ対象の存在（404）→ DoD（400、制約1）→ 成否と失敗の理由の照合（400、代替フロー4a）。権限のない操作者に Review の状態を
 * 明かさず、状態が不整合ならデモ対象と入力の照合はしない。
 */
@Service
@Transactional
class DemonstrateIncrementCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ReviewScrumTeamQuery reviewScrumTeamQuery;
  private final ReviewSprintBacklogQuery reviewSprintBacklogQuery;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  DemonstrateIncrementCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ReviewScrumTeamQuery reviewScrumTeamQuery,
      ReviewSprintBacklogQuery reviewSprintBacklogQuery,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.reviewScrumTeamQuery = reviewScrumTeamQuery;
    this.reviewSprintBacklogQuery = reviewSprintBacklogQuery;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * インクリメントのデモを記録する。
   *
   * @param command 記録するデモ
   * @return デモを記録した Sprint Review の ID
   * @throws EntityNotFoundException Sprint Review が開始されていない、対象 Sprint・チームが存在しない、または準備したデモ対象でない場合
   * @throws SprintReviewPermissionDeniedException 操作者が対象チームの開発者でない場合
   * @throws IllegalStateException Sprint Review が開催中でない場合
   * @throws IllegalArgumentException デモ対象の項目が DoD を満たしていない、または成否と失敗の理由が矛盾する場合
   */
  public SnowflakeId execute(DemonstrateIncrementCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    ReviewScrumTeam team =
        reviewScrumTeamQuery
            .findById(target.scrumTeamId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Scrum Team not found: " + target.scrumTeamId().value()));
    requireDeveloper(team, actorEmployeeId);
    review.requireDemonstrable();
    SprintReviewDemoTarget demoTarget =
        review
            .findDemoTarget(command.demoTargetId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Demo target not found in Sprint Review: "
                            + command.demoTargetId().value()));
    requireDone(demoTarget, sprintId);

    LocalDateTime now = LocalDateTime.now(clock);
    review.demonstrate(
        demoTarget.getId(),
        command.description(),
        command.outcome(),
        command.result(),
        command.failureReason(),
        now);
    SprintReview saved = sprintReviewRepository.save(review);

    eventPublisher.publishEvent(
        new IncrementDemonstrated(
            demoTarget.getId(),
            saved.getId(),
            saved.getSprintId(),
            demoTarget.getIncrementName(),
            command.outcome(),
            command.result(),
            command.failureReason(),
            actorEmployeeId,
            now));
    return saved.getId();
  }

  /** 操作者がチームの開発者であることを検査する（関連アクター ACT-04、判定は {@link ReviewScrumTeam#isDeveloper}）。 */
  private static void requireDeveloper(ReviewScrumTeam team, SnowflakeId actorEmployeeId) {
    if (!team.isDeveloper(actorEmployeeId)) {
      throw new SprintReviewPermissionDeniedException(
          "Only a developer of the team can demonstrate an increment: employee "
              + actorEmployeeId.value());
    }
  }

  /**
   * デモ対象の Sprint Backlog 項目が、記録時点で完了（Definition of Done を満たしている）であることを照合する（制約1）。
   *
   * <p>準備（UC-SR-002）の後に完了でなくなった、または論理削除された項目はデモできない。
   */
  private void requireDone(SprintReviewDemoTarget demoTarget, SnowflakeId sprintId) {
    SnowflakeId itemId = demoTarget.getSprintBacklogItemId();
    boolean done =
        reviewSprintBacklogQuery.findBySprintId(sprintId).stream()
            .filter(item -> item.sprintBacklogItemId().equals(itemId))
            .anyMatch(ReviewSprintBacklogItem::done);
    if (!done) {
      throw new IllegalArgumentException(
          "Demo target must be a done item of the sprint: " + itemId.value());
    }
  }
}
