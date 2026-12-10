package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewPrepared;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Sprint Review 準備コマンドサービス（UC-SR-002）。
 *
 * <p>準備中の Sprint Review に成果・デモ対象・未完了の理由を記録して準備完了にし、EVT-SR-002（{@link
 * SprintReviewPrepared}）を発行する。準備できるのは対象 Sprint のチームの PO・SM・開発者のみ。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ Sprint
 * Backlog との照合（400）。権限のない操作者に Review の状態を明かさず、状態が不整合なら入力の照合はしない。
 */
@Service
@Transactional
class PrepareSprintReviewCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ReviewSprintBacklogQuery reviewSprintBacklogQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  PrepareSprintReviewCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ReviewSprintBacklogQuery reviewSprintBacklogQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.reviewSprintBacklogQuery = reviewSprintBacklogQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Sprint Review を準備する。
   *
   * @param command 準備内容
   * @return 準備した Sprint Review の ID
   * @throws EntityNotFoundException Sprint Review が開始されていない、または対象 Sprint が存在しない場合
   * @throws SprintReviewPermissionDeniedException 操作者が対象チームの PO・SM・開発者でない場合
   * @throws IllegalStateException Sprint Review が準備中でない場合
   * @throws IllegalArgumentException 準備内容が対象 Sprint の Sprint Backlog と一致しない場合
   */
  public SnowflakeId execute(PrepareSprintReviewCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        sprintReviewRepository
            .findBySprintId(sprintId)
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Sprint Review not found for sprint: " + sprintId.value()));
    ReviewTargetSprint target =
        reviewTargetSprintQuery
            .findById(sprintId)
            .orElseThrow(
                () -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    if (!scrumTeamRoleCheck.isTeamMember(target.scrumTeamId(), actorEmployeeId)) {
      throw new SprintReviewPermissionDeniedException(
          "Only a member of the team can prepare a Sprint Review: employee "
              + actorEmployeeId.value());
    }
    review.requirePreparable();
    reconcile(command, reviewSprintBacklogQuery.findBySprintId(sprintId));

    LocalDateTime now = LocalDateTime.now(clock);
    review.prepare(
        command.summary(),
        command.demoTargets().stream()
            .map(
                demo ->
                    SprintReviewDemoTarget.create(
                        snowflakeIdGenerator.nextIdValue(),
                        demo.incrementName(),
                        demo.description(),
                        demo.sprintBacklogItemId()))
            .toList(),
        command.incompleteItems().stream()
            .map(
                item ->
                    SprintReviewIncompleteItem.create(
                        snowflakeIdGenerator.nextIdValue(),
                        item.sprintBacklogItemId(),
                        item.reason()))
            .toList(),
        now);
    SprintReview saved = sprintReviewRepository.save(review);

    eventPublisher.publishEvent(
        new SprintReviewPrepared(
            saved.getId(),
            saved.getSprintId(),
            actorEmployeeId,
            now,
            saved.getSummary(),
            command.demoTargets().stream()
                .map(PrepareSprintReviewCommand.DemoTarget::incrementName)
                .toList()));
    return saved.getId();
  }

  /** 準備内容を対象 Sprint の Sprint Backlog と照合する（制約2・3、代替フロー5a）。 */
  private static void reconcile(
      PrepareSprintReviewCommand command, List<ReviewSprintBacklogItem> backlog) {
    Map<SnowflakeId, Boolean> doneByItemId = new HashMap<>();
    for (ReviewSprintBacklogItem item : backlog) {
      doneByItemId.put(item.sprintBacklogItemId(), item.done());
    }

    List<PrepareSprintReviewCommand.DemoTarget> demoTargets = command.demoTargets();
    if (demoTargets.isEmpty() && !command.proceedWithoutDemo()) {
      throw new IllegalArgumentException(
          "No demo target is specified. Confirm proceedWithoutDemo to prepare without a demo");
    }
    Set<String> incrementNames = new HashSet<>();
    Set<SnowflakeId> demoItemIds = new HashSet<>();
    for (PrepareSprintReviewCommand.DemoTarget demo : demoTargets) {
      SnowflakeId itemId = demo.sprintBacklogItemId();
      if (!incrementNames.add(demo.incrementName())) {
        throw new IllegalArgumentException(
            "Duplicate increment name in demo targets: " + demo.incrementName());
      }
      if (!demoItemIds.add(itemId)) {
        throw new IllegalArgumentException(
            "Duplicate sprint backlog item in demo targets: " + itemId.value());
      }
      if (!Boolean.TRUE.equals(doneByItemId.get(itemId))) {
        throw new IllegalArgumentException(
            "Demo target must be a done item of the sprint: " + itemId.value());
      }
    }

    Set<SnowflakeId> reasonedItemIds = new HashSet<>();
    for (PrepareSprintReviewCommand.IncompleteItem item : command.incompleteItems()) {
      SnowflakeId itemId = item.sprintBacklogItemId();
      if (!reasonedItemIds.add(itemId)) {
        throw new IllegalArgumentException(
            "Duplicate sprint backlog item in incomplete items: " + itemId.value());
      }
      if (item.reason().isBlank()) {
        throw new IllegalArgumentException(
            "Reason is required for incomplete item: " + itemId.value());
      }
      if (!Boolean.FALSE.equals(doneByItemId.get(itemId))) {
        throw new IllegalArgumentException(
            "Incomplete item must be a not-done item of the sprint: " + itemId.value());
      }
    }
    Set<SnowflakeId> notDoneItemIds =
        doneByItemId.entrySet().stream()
            .filter(entry -> !entry.getValue())
            .map(Map.Entry::getKey)
            .collect(Collectors.toSet());
    if (!reasonedItemIds.equals(notDoneItemIds)) {
      notDoneItemIds.removeAll(reasonedItemIds);
      throw new IllegalArgumentException(
          "Reason is required for every not-done item of the sprint: missing "
              + notDoneItemIds.stream().map(id -> String.valueOf(id.value())).sorted().toList());
    }
  }
}
