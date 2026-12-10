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
import undecided.agiloom.sprintExecution.spi.IncrementConfirmed;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * インクリメント完成確認コマンドサービス（UC-SP-015）。
 *
 * <p>Sprint Backlog項目（INF-SP-03）を完成の定義（DoD）と照合し、満たす場合に完了へ更新して
 * アクティビティ（INF-SP-07）を記録する。更新後に EVT-SP-012（{@link IncrementConfirmed}）、記録後に
 * EVT-SP-016（{@link ActivityRecorded}）を発行する。照合と遷移の検証は {@link
 * SprintBacklogItem#confirmIncrement} が保存・記録・発行より前に行う。
 */
@Service
@Transactional
public class ConfirmIncrementCommandService {

  private final SprintBacklogItemLookup sprintBacklogItemLookup;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final ActivityRepository activityRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public ConfirmIncrementCommandService(
      SprintRepository sprintRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      ActivityRepository activityRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintBacklogItemLookup =
        new SprintBacklogItemLookup(sprintRepository, sprintBacklogItemRepository);
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.activityRepository = activityRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Sprint Backlog項目のインクリメントを完成確認する。
   *
   * @param command 完成確認の内容
   * @return 完成確認したSprint Backlog項目のID
   * @throws IllegalArgumentException 入力が不足している、または備考が最大文字数を超える場合
   * @throws EntityNotFoundException 対象スプリントまたはSprint Backlog項目が存在しない（論理削除済み・別スプリント所属を含む）場合
   * @throws IllegalStateException 完成の定義を満たさない、または完了へ遷移できない状態の場合
   */
  public SnowflakeId execute(@NonNull ConfirmIncrementCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId itemId = require(command.getSprintBacklogItemId(), "sprintBacklogItemId");
    boolean definitionOfDoneSatisfied =
        require(command.getDefinitionOfDoneSatisfied(), "definitionOfDoneSatisfied");
    SnowflakeId actorId = require(command.getActorEmployeeId(), "actorEmployeeId");
    String notes = checkConfirmationNotes(command.getConfirmationNotes());

    sprintBacklogItemLookup.requireActiveSprint(sprintId);
    SprintBacklogItem item = sprintBacklogItemLookup.requireItemInSprint(sprintId, itemId);

    TaskStatus oldStatus = item.getStatus();
    LocalDateTime now = LocalDateTime.now(clock);
    item.confirmIncrement(definitionOfDoneSatisfied, now);
    SprintBacklogItem saved = sprintBacklogItemRepository.save(item);

    Activity activity =
        activityRepository.save(
            Activity.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                actorId,
                ActivityType.INCREMENT_CONFIRMED,
                oldStatus + " → " + saved.getStatus(),
                saved.getId(),
                now));

    eventPublisher.publishEvent(
        new IncrementConfirmed(
            saved.getId(), saved.getSprintId(), saved.getBacklogItemId(), actorId, notes, now));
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

  /** 備考は任意・最大 {@link IncrementConfirmed#CONFIRMATION_NOTES_MAX_LENGTH} 文字。 */
  private static @Nullable String checkConfirmationNotes(@Nullable String notes) {
    if (notes != null && notes.length() > IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Increment confirmation notes must be at most "
              + IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH
              + " characters");
    }
    return notes;
  }

  private static <T> T require(@Nullable T value, String name) {
    if (value == null) {
      throw new IllegalArgumentException("Increment confirmation " + name + " must not be null");
    }
    return value;
  }
}
