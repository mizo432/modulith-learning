package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.BoardUpdated;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * ボード更新コマンドサービス（UC-SP-008）。
 *
 * <p>カンバンボード上で Sprint Backlog項目（INF-SP-03）の状態を移動し、アクティビティ（INF-SP-07）を記録する。
 * 移動後に EVT-SP-007（{@link BoardUpdated}）、記録後に EVT-SP-016（{@link ActivityRecorded}）を発行する。
 * 遷移ルールの検証は {@link SprintBacklogItem#moveTo} が行う。
 */
@Service
@Transactional
public class MoveSprintBacklogItemCommandService {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final ActivityRepository activityRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public MoveSprintBacklogItemCommandService(
      SprintRepository sprintRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      ActivityRepository activityRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.activityRepository = activityRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Sprint Backlog項目の状態を移動する。
   *
   * @param command 移動内容
   * @return 移動したSprint Backlog項目のID
   * @throws IllegalArgumentException 入力が不足している場合
   * @throws EntityNotFoundException 対象スプリントまたはSprint Backlog項目が存在しない（論理削除済み・別スプリント所属を含む）場合
   * @throws IllegalStateException 定義されていない状態遷移、または担当者未設定で作業中へ移動しようとした場合
   */
  public SnowflakeId execute(@NonNull MoveSprintBacklogItemCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId itemId = require(command.getSprintBacklogItemId(), "sprintBacklogItemId");
    TaskStatus targetStatus = require(command.getTargetStatus(), "targetStatus");
    SnowflakeId actorId = require(command.getActorEmployeeId(), "actorEmployeeId");

    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    SprintBacklogItem item =
        sprintBacklogItemRepository
            .findById(itemId)
            .filter(found -> found.getDeletedAt() == null)
            .filter(found -> sprintId.equals(found.getSprintId()))
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Sprint Backlog item not found: " + itemId.value()));

    TaskStatus oldStatus = item.getStatus();
    LocalDateTime now = LocalDateTime.now(clock);
    item.moveTo(targetStatus, now);
    SprintBacklogItem saved = sprintBacklogItemRepository.save(item);

    Activity activity =
        activityRepository.save(
            Activity.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                actorId,
                ActivityType.BOARD_UPDATED,
                oldStatus + " → " + targetStatus,
                saved.getId(),
                now));

    eventPublisher.publishEvent(
        new BoardUpdated(
            saved.getId(),
            saved.getSprintId(),
            saved.getBacklogItemId(),
            oldStatus,
            saved.getStatus(),
            actorId,
            now));
    eventPublisher.publishEvent(
        new ActivityRecorded(
            activity.getId(),
            activity.getSprintId(),
            activity.getActorId(),
            activity.getActivityType(),
            activity.getDescription(),
            activity.getTargetItemId(),
            now));
    return saved.getId();
  }

  private static <T> T require(@Nullable T value, String name) {
    if (value == null) {
      throw new IllegalArgumentException("Board update " + name + " must not be null");
    }
    return value;
  }
}
