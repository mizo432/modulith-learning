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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.agiloom.requirementBacklog.spi.StoryMapUpdated;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Story Map Story（配置）コマンドサービス（UC-BL-023 第1段）。
 *
 * <p>既存バックログ項目の配置・移動・削除・並べ替えを扱います。Storyは参照であり複製しません。
 * 1つのStoryを複数のTaskに配置できます（BR-USM-06）。同一Task内の重複配置は競合エラーです。
 * 編集はチームメンバーのみ可能です。
 */
@Service
@Transactional
class StoryMapStoryCommandService {

  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapActivityRepository storyMapActivityRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final StoryMapSupport support;
  private final StoryMapHistoryRecorder historyRecorder;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapStoryCommandService(
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull StoryMapSupport support,
      @NonNull StoryMapHistoryRecorder historyRecorder,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.backlogItemRepository = backlogItemRepository;
    this.support = support;
    this.historyRecorder = historyRecorder;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** 既存バックログ項目をTaskに配置します。表示順序は末尾です。 */
  public SnowflakeId execute(@NonNull PlaceStoryMapStoryCommand command) {
    StoryMapTask task = requireTask(command.taskId());
    StoryMap storyMap = requireMapOf(task);
    support.requireEditor(storyMap, command.actorEmployeeId());
    BacklogItem item =
        backlogItemRepository
            .findById(command.backlogItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Backlog item not found: " + command.backlogItemId()));
    if (!item.getScrumTeamId().equals(storyMap.getScrumTeamId())) {
      throw new IllegalArgumentException("Backlog item belongs to another scrum team");
    }
    if (storyMapStoryRepository
        .findByTaskIdAndBacklogItemId(task.getId(), item.getId())
        .isPresent()) {
      throw new IllegalStateException("Backlog item is already placed in the task");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    StoryMapStory placement =
        StoryMapStory.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .taskId(task.getId())
            .backlogItemId(item.getId())
            .displayOrder(nextOrderOf(task.getId()))
            .createdAt(now)
            .build();
    placement = storyMapStoryRepository.save(placement);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.CREATE,
        StoryMapChangeTarget.STORY,
        placement.getId(),
        "Story「" + item.getTitle() + "」をTask「" + task.getName() + "」に配置",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
    return placement.getId();
  }

  /** 配置を別のTaskへ移動します。表示順序は移動先の末尾です。 */
  public void execute(@NonNull MoveStoryMapStoryCommand command) {
    StoryMapStory placement = requirePlacement(command.placementId());
    StoryMapTask sourceTask = requireTask(placement.getTaskId());
    StoryMap storyMap = requireMapOf(sourceTask);
    support.requireEditor(storyMap, command.actorEmployeeId());
    StoryMapTask targetTask = requireTask(command.targetTaskId());
    StoryMapActivity targetActivity = requireActivity(targetTask.getActivityId());
    if (!targetActivity.getStoryMapId().equals(storyMap.getId())) {
      throw new IllegalArgumentException("Target task belongs to another story map");
    }
    if (!targetTask.getId().equals(sourceTask.getId())
        && storyMapStoryRepository
            .findByTaskIdAndBacklogItemId(targetTask.getId(), placement.getBacklogItemId())
            .isPresent()) {
      throw new IllegalStateException("Backlog item is already placed in the target task");
    }
    placement.moveTo(targetTask.getId(), nextOrderOf(targetTask.getId()));
    storyMapStoryRepository.save(placement);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.UPDATE,
        StoryMapChangeTarget.STORY,
        placement.getId(),
        "配置をTask「" + targetTask.getName() + "」へ移動",
        command.actorEmployeeId());
    LocalDateTime now = LocalDateTime.now(clock);
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** 配置を削除します。バックログ項目自体は削除しません。 */
  public void execute(@NonNull RemoveStoryMapStoryCommand command) {
    StoryMapStory placement = requirePlacement(command.placementId());
    StoryMapTask task = requireTask(placement.getTaskId());
    StoryMap storyMap = requireMapOf(task);
    support.requireEditor(storyMap, command.actorEmployeeId());
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.DELETE,
        StoryMapChangeTarget.STORY,
        placement.getId(),
        "配置を解除",
        command.actorEmployeeId());
    storyMapStoryRepository.delete(placement);
    LocalDateTime now = LocalDateTime.now(clock);
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** 配置を指定順に並べ替えます。ID集合が既存と一致しない場合はエラーです。 */
  public void execute(@NonNull ReorderStoryMapStoriesCommand command) {
    StoryMapTask task = requireTask(command.taskId());
    StoryMap storyMap = requireMapOf(task);
    support.requireEditor(storyMap, command.actorEmployeeId());
    List<StoryMapStory> existing =
        storyMapStoryRepository.findByTaskIdOrderByDisplayOrderAsc(task.getId());
    Map<SnowflakeId, StoryMapStory> byId =
        existing.stream().collect(Collectors.toMap(StoryMapStory::getId, Function.identity()));
    if (byId.size() != command.placementIds().size()
        || !byId.keySet().equals(new HashSet<>(command.placementIds()))) {
      throw new IllegalArgumentException("Reorder ids must match existing placements");
    }
    for (int i = 0; i < command.placementIds().size(); i++) {
      StoryMapStory placement = Objects.requireNonNull(byId.get(command.placementIds().get(i)));
      placement.changeDisplayOrder(i);
      storyMapStoryRepository.save(placement);
    }
    LocalDateTime now = LocalDateTime.now(clock);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.REORDER,
        StoryMapChangeTarget.STORY,
        null,
        "Storyを並べ替え",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  private int nextOrderOf(SnowflakeId taskId) {
    return storyMapStoryRepository.findByTaskIdOrderByDisplayOrderAsc(taskId).stream()
            .mapToInt(StoryMapStory::getDisplayOrder)
            .max()
            .orElse(-1)
        + 1;
  }

  private StoryMap requireMapOf(StoryMapTask task) {
    StoryMapActivity activity = requireActivity(task.getActivityId());
    return support.requireMap(activity.getStoryMapId());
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

  private StoryMapStory requirePlacement(SnowflakeId placementId) {
    return storyMapStoryRepository
        .findById(placementId)
        .orElseThrow(
            () -> new IllegalArgumentException("Story map story not found: " + placementId));
  }

  private void publishUpdated(StoryMap storyMap, SnowflakeId actorEmployeeId, LocalDateTime now) {
    eventPublisher.publishEvent(
        new StoryMapUpdated(storyMap.getId(), storyMap.getScrumTeamId(), actorEmployeeId, now));
  }
}
