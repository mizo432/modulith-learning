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
 * Story Map Activityコマンドサービス（UC-BL-023 第1段）。
 *
 * <p>Activityの追加・更新・削除・並べ替えを扱います。編集はチームメンバーのみ可能です。
 */
@Service
@Transactional
class StoryMapActivityCommandService {

  private final StoryMapActivityRepository storyMapActivityRepository;
  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapSupport support;
  private final StoryMapHistoryRecorder historyRecorder;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapActivityCommandService(
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapSupport support,
      @NonNull StoryMapHistoryRecorder historyRecorder,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.support = support;
    this.historyRecorder = historyRecorder;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** Activityを追加します。表示順序は末尾です。 */
  public SnowflakeId execute(@NonNull AddStoryMapActivityCommand command) {
    validateName(command.name());
    validateDescription(command.description());
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    List<StoryMapActivity> existing =
        storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMap.getId());
    int nextOrder =
        existing.stream().mapToInt(StoryMapActivity::getDisplayOrder).max().orElse(-1) + 1;
    LocalDateTime now = LocalDateTime.now(clock);
    StoryMapActivity activity =
        StoryMapActivity.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .storyMapId(storyMap.getId())
            .name(command.name())
            .description(command.description())
            .personaId(command.personaId())
            .displayOrder(nextOrder)
            .createdAt(now)
            .updatedAt(now)
            .build();
    activity = storyMapActivityRepository.save(activity);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.CREATE,
        StoryMapChangeTarget.ACTIVITY,
        activity.getId(),
        "Activity「" + activity.getName() + "」を作成",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
    return activity.getId();
  }

  /** Activityの名称・説明・Personaを更新します。 */
  public void execute(@NonNull UpdateStoryMapActivityCommand command) {
    validateName(command.name());
    validateDescription(command.description());
    StoryMapActivity activity = requireActivity(command.activityId());
    StoryMap storyMap = support.requireMap(activity.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    LocalDateTime now = LocalDateTime.now(clock);
    activity.update(command.name(), command.description(), command.personaId(), now);
    storyMapActivityRepository.save(activity);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.UPDATE,
        StoryMapChangeTarget.ACTIVITY,
        activity.getId(),
        "Activity「" + activity.getName() + "」を更新",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** Activityを配下のTask・配置ごと削除します。 */
  public void execute(@NonNull DeleteStoryMapActivityCommand command) {
    StoryMapActivity activity = requireActivity(command.activityId());
    StoryMap storyMap = support.requireMap(activity.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    List<StoryMapTask> tasks =
        storyMapTaskRepository.findByActivityIdIn(List.of(activity.getId()));
    List<SnowflakeId> taskIds = tasks.stream().map(StoryMapTask::getId).toList();
    if (!taskIds.isEmpty()) {
      storyMapStoryRepository.deleteByTaskIdIn(taskIds);
    }
    storyMapTaskRepository.deleteByActivityId(activity.getId());
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.DELETE,
        StoryMapChangeTarget.ACTIVITY,
        activity.getId(),
        "Activity「" + activity.getName() + "」を削除",
        command.actorEmployeeId());
    storyMapActivityRepository.delete(activity);
    LocalDateTime now = LocalDateTime.now(clock);
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** Activityを指定順に並べ替えます。ID集合が既存と一致しない場合はエラーです。 */
  public void execute(@NonNull ReorderStoryMapActivitiesCommand command) {
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    List<StoryMapActivity> existing =
        storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMap.getId());
    Map<SnowflakeId, StoryMapActivity> byId =
        existing.stream().collect(Collectors.toMap(StoryMapActivity::getId, Function.identity()));
    if (byId.size() != command.activityIds().size()
        || !byId.keySet().equals(new HashSet<>(command.activityIds()))) {
      throw new IllegalArgumentException("Reorder ids must match existing activities");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    for (int i = 0; i < command.activityIds().size(); i++) {
      StoryMapActivity activity = Objects.requireNonNull(byId.get(command.activityIds().get(i)));
      activity.changeDisplayOrder(i, now);
      storyMapActivityRepository.save(activity);
    }
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.REORDER,
        StoryMapChangeTarget.ACTIVITY,
        null,
        "Activityを並べ替え",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  private StoryMapActivity requireActivity(SnowflakeId activityId) {
    return storyMapActivityRepository
        .findById(activityId)
        .orElseThrow(() -> new IllegalArgumentException("Story map activity not found: " + activityId));
  }

  private void validateName(String name) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Story map activity name must not be empty");
    }
    if (name.length() > StoryMapActivity.NAME_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Story map activity name must not exceed "
              + StoryMapActivity.NAME_MAX_LENGTH
              + " characters");
    }
  }

  private void validateDescription(@Nullable String description) {
    if (description != null && description.length() > StoryMapActivity.DESCRIPTION_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Story map activity description must not exceed "
              + StoryMapActivity.DESCRIPTION_MAX_LENGTH
              + " characters");
    }
  }

  private void publishUpdated(StoryMap storyMap, SnowflakeId actorEmployeeId, LocalDateTime now) {
    eventPublisher.publishEvent(
        new StoryMapUpdated(storyMap.getId(), storyMap.getScrumTeamId(), actorEmployeeId, now));
  }
}
