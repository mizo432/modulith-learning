package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.agiloom.requirementBacklog.spi.StoryMapUpdated;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Story Map Taskコマンドサービス（UC-BL-023 第1段）。
 *
 * <p>Taskの追加・更新（Activity間の移動を含む）・削除・並べ替えを扱います。
 * 編集はチームメンバーのみ可能です。
 */
@Service
@Transactional
class StoryMapTaskCommandService {

  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapActivityRepository storyMapActivityRepository;
  private final StoryMapSupport support;
  private final StoryMapHistoryRecorder historyRecorder;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapTaskCommandService(
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull StoryMapSupport support,
      @NonNull StoryMapHistoryRecorder historyRecorder,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.support = support;
    this.historyRecorder = historyRecorder;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** Taskを追加します。表示順序は末尾です。 */
  public SnowflakeId execute(@NonNull AddStoryMapTaskCommand command) {
    validateTexts(command);
    StoryMapActivity activity = requireActivity(command.activityId());
    StoryMap storyMap = support.requireMap(activity.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    int nextOrder = nextOrderOf(command.activityId());
    LocalDateTime now = LocalDateTime.now(clock);
    StoryMapTask task =
        StoryMapTask.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .activityId(activity.getId())
            .name(command.name())
            .description(command.description())
            .expectedOutcome(command.expectedOutcome())
            .painPoint(command.painPoint())
            .opportunity(command.opportunity())
            .displayOrder(nextOrder)
            .createdAt(now)
            .updatedAt(now)
            .build();
    task = storyMapTaskRepository.save(task);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.CREATE,
        StoryMapChangeTarget.TASK,
        task.getId(),
        "Task「" + task.getName() + "」を作成",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
    return task.getId();
  }

  /** Taskを更新します。所属Activityが変わる場合は移動し、移動先の末尾に配置します。 */
  public void execute(@NonNull UpdateStoryMapTaskCommand command) {
    validateTexts(command);
    StoryMapTask task = requireTask(command.taskId());
    StoryMapActivity currentActivity = requireActivity(task.getActivityId());
    StoryMap storyMap = support.requireMap(currentActivity.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    LocalDateTime now = LocalDateTime.now(clock);
    task.update(
        command.name(),
        command.description(),
        command.expectedOutcome(),
        command.painPoint(),
        command.opportunity(),
        now);
    if (!command.targetActivityId().equals(task.getActivityId())) {
      StoryMapActivity targetActivity = requireActivity(command.targetActivityId());
      if (!targetActivity.getStoryMapId().equals(storyMap.getId())) {
        throw new IllegalArgumentException("Target activity belongs to another story map");
      }
      task.moveTo(targetActivity.getId(), nextOrderOf(targetActivity.getId()), now);
    }
    storyMapTaskRepository.save(task);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.UPDATE,
        StoryMapChangeTarget.TASK,
        task.getId(),
        "Task「" + task.getName() + "」を更新",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** Taskを配下の配置ごと削除します。 */
  public void execute(@NonNull DeleteStoryMapTaskCommand command) {
    StoryMapTask task = requireTask(command.taskId());
    StoryMapActivity activity = requireActivity(task.getActivityId());
    StoryMap storyMap = support.requireMap(activity.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    storyMapStoryRepository.deleteByTaskId(task.getId());
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.DELETE,
        StoryMapChangeTarget.TASK,
        task.getId(),
        "Task「" + task.getName() + "」を削除",
        command.actorEmployeeId());
    storyMapTaskRepository.delete(task);
    LocalDateTime now = LocalDateTime.now(clock);
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** Taskを指定順に並べ替えます。ID集合が既存と一致しない場合はエラーです。 */
  public void execute(@NonNull ReorderStoryMapTasksCommand command) {
    StoryMapActivity activity = requireActivity(command.activityId());
    StoryMap storyMap = support.requireMap(activity.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    List<StoryMapTask> existing =
        storyMapTaskRepository.findByActivityIdOrderByDisplayOrderAsc(activity.getId());
    Map<SnowflakeId, StoryMapTask> byId =
        existing.stream().collect(Collectors.toMap(StoryMapTask::getId, Function.identity()));
    if (byId.size() != command.taskIds().size()
        || !byId.keySet().equals(new HashSet<>(command.taskIds()))) {
      throw new IllegalArgumentException("Reorder ids must match existing tasks");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    for (int i = 0; i < command.taskIds().size(); i++) {
      StoryMapTask task = Objects.requireNonNull(byId.get(command.taskIds().get(i)));
      task.changeDisplayOrder(i, now);
      storyMapTaskRepository.save(task);
    }
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.REORDER,
        StoryMapChangeTarget.TASK,
        null,
        "Taskを並べ替え",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  private int nextOrderOf(SnowflakeId activityId) {
    return storyMapTaskRepository.findByActivityIdOrderByDisplayOrderAsc(activityId).stream()
            .mapToInt(StoryMapTask::getDisplayOrder)
            .max()
            .orElse(-1)
        + 1;
  }

  private StoryMapActivity requireActivity(SnowflakeId activityId) {
    return storyMapActivityRepository
        .findById(activityId)
        .orElseThrow(
            () -> new IllegalArgumentException("Story map activity not found: " + activityId));
  }

  private StoryMapTask requireTask(SnowflakeId taskId) {
    return storyMapTaskRepository
        .findById(taskId)
        .orElseThrow(() -> new IllegalArgumentException("Story map task not found: " + taskId));
  }

  private void validateTexts(@NonNull AddStoryMapTaskCommand command) {
    validateTexts(
        command.name(),
        command.description(),
        command.expectedOutcome(),
        command.painPoint(),
        command.opportunity());
  }

  private void validateTexts(@NonNull UpdateStoryMapTaskCommand command) {
    validateTexts(
        command.name(),
        command.description(),
        command.expectedOutcome(),
        command.painPoint(),
        command.opportunity());
  }

  private void validateTexts(
      String name, @Nullable String description, @Nullable String expectedOutcome, @Nullable String painPoint, @Nullable String opportunity) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Story map task name must not be empty");
    }
    if (name.length() > StoryMapTask.NAME_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Story map task name must not exceed " + StoryMapTask.NAME_MAX_LENGTH + " characters");
    }
    validateText(description, "description");
    validateText(expectedOutcome, "expectedOutcome");
    validateText(painPoint, "painPoint");
    validateText(opportunity, "opportunity");
  }

  private void validateText(@Nullable String value, String field) {
    if (value != null && value.length() > StoryMapTask.TEXT_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Story map task " + field + " must not exceed " + StoryMapTask.TEXT_MAX_LENGTH + " characters");
    }
  }

  private void publishUpdated(StoryMap storyMap, SnowflakeId actorEmployeeId, LocalDateTime now) {
    eventPublisher.publishEvent(
        new StoryMapUpdated(storyMap.getId(), storyMap.getScrumTeamId(), actorEmployeeId, now));
  }
}
