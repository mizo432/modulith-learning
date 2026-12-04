package undecided.agiloom.requirementBacklog.internal;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Story Mapクエリサービス（UC-BL-023 第1段）。
 *
 * <p>参照はチームメンバーとステークホルダーが可能です。ツリー取得では配置先の
 * バックログ項目（タイトル・ストーリーポイント・状態）を解決して返します。
 */
@Service
@Transactional(readOnly = true)
class StoryMapQueryService {

  private final StoryMapRepository storyMapRepository;
  private final StoryMapActivityRepository storyMapActivityRepository;
  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapPersonaRepository storyMapPersonaRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final StoryMapSupport support;

  StoryMapQueryService(
      @NonNull StoryMapRepository storyMapRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapPersonaRepository storyMapPersonaRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull StoryMapSupport support) {
    this.storyMapRepository = storyMapRepository;
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.storyMapPersonaRepository = storyMapPersonaRepository;
    this.backlogItemRepository = backlogItemRepository;
    this.support = support;
  }

  /** チームのStory Map一覧を作成順で取得します。参照権限が必要です。 */
  public List<StoryMap> findMaps(
      @NonNull SnowflakeId scrumTeamId, @NonNull SnowflakeId actorEmployeeId) {
    ScrumTeamSubset team = support.requireTeam(scrumTeamId);
    support.requireViewer(team, actorEmployeeId);
    return storyMapRepository.findByScrumTeamIdOrderByCreatedAtAsc(scrumTeamId);
  }

  /** Story Mapのツリーを取得します。参照権限が必要です。 */
  public StoryMapTreeData getTree(
      @NonNull SnowflakeId storyMapId, @NonNull SnowflakeId actorEmployeeId) {
    StoryMap storyMap = support.requireMap(storyMapId);
    support.requireViewer(storyMap, actorEmployeeId);
    List<StoryMapActivity> activities =
        storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMapId);
    List<SnowflakeId> activityIds = activities.stream().map(StoryMapActivity::getId).toList();
    List<StoryMapTask> tasks =
        activityIds.isEmpty() ? List.of() : storyMapTaskRepository.findByActivityIdIn(activityIds);
    List<SnowflakeId> taskIds = tasks.stream().map(StoryMapTask::getId).toList();
    List<StoryMapStory> placements =
        taskIds.isEmpty() ? List.of() : storyMapStoryRepository.findByTaskIdIn(taskIds);
    List<SnowflakeId> itemIds =
        placements.stream().map(StoryMapStory::getBacklogItemId).distinct().toList();
    Map<SnowflakeId, BacklogItem> itemsById = new HashMap<>();
    if (!itemIds.isEmpty()) {
      backlogItemRepository.findAllById(itemIds).forEach(item -> itemsById.put(item.getId(), item));
    }
    Map<SnowflakeId, List<StoryMapStory>> placementsByTask =
        placements.stream().collect(Collectors.groupingBy(StoryMapStory::getTaskId));
    Map<SnowflakeId, List<StoryMapTask>> tasksByActivity =
        tasks.stream().collect(Collectors.groupingBy(StoryMapTask::getActivityId));
    List<StoryMapTreeData.ActivityNode> activityNodes =
        activities.stream()
            .map(
                activity ->
                    new StoryMapTreeData.ActivityNode(
                        activity,
                        tasksByActivity.getOrDefault(activity.getId(), List.of()).stream()
                            .sorted(Comparator.comparingInt(StoryMapTask::getDisplayOrder))
                            .map(
                                task ->
                                    new StoryMapTreeData.TaskNode(
                                        task,
                                        placementsByTask
                                            .getOrDefault(task.getId(), List.of()).stream()
                                            .sorted(
                                                Comparator.comparingInt(
                                                    StoryMapStory::getDisplayOrder))
                                            .filter(p -> itemsById.containsKey(p.getBacklogItemId()))
                                            .map(
                                                p ->
                                                    new StoryMapTreeData.StoryNode(
                                                        p, Objects.requireNonNull(itemsById.get(p.getBacklogItemId()))))
                                            .toList()))
                            .toList()))
            .toList();
    return new StoryMapTreeData(
        storyMap,
        storyMapPersonaRepository.findByStoryMapIdOrderByCreatedAtAsc(storyMapId),
        activityNodes);
  }

  /** Story MapをIDで取得します。存在しない場合は例外をスローします。 */
  public StoryMap findById(@NonNull SnowflakeId storyMapId) {
    return support.requireMap(storyMapId);
  }

  /** ActivityをIDで取得します。存在しない場合は例外をスローします。 */
  public StoryMapActivity findActivityById(@NonNull SnowflakeId activityId) {
    return storyMapActivityRepository
        .findById(activityId)
        .orElseThrow(
            () -> new IllegalArgumentException("Story map activity not found: " + activityId));
  }

  /** TaskをIDで取得します。存在しない場合は例外をスローします。 */
  public StoryMapTask findTaskById(@NonNull SnowflakeId taskId) {
    return storyMapTaskRepository
        .findById(taskId)
        .orElseThrow(() -> new IllegalArgumentException("Story map task not found: " + taskId));
  }

  /** ActivityからそのStory Mapのツリーを取得します。参照権限が必要です。 */
  public StoryMapTreeData getTreeByActivityId(
      @NonNull SnowflakeId activityId, @NonNull SnowflakeId actorEmployeeId) {
    StoryMapActivity activity = findActivityById(activityId);
    return getTree(activity.getStoryMapId(), actorEmployeeId);
  }

  /** TaskからそのStory Mapのツリーを取得します。参照権限が必要です。 */
  public StoryMapTreeData getTreeByTaskId(
      @NonNull SnowflakeId taskId, @NonNull SnowflakeId actorEmployeeId) {
    StoryMapTask task = findTaskById(taskId);
    return getTreeByActivityId(task.getActivityId(), actorEmployeeId);
  }

  /** 配置からそのStory Mapのツリーを取得します。参照権限が必要です。 */
  public StoryMapTreeData getTreeByPlacementId(
      @NonNull SnowflakeId placementId, @NonNull SnowflakeId actorEmployeeId) {
    StoryMapStory placement =
        storyMapStoryRepository
            .findById(placementId)
            .orElseThrow(
                () -> new IllegalArgumentException("Story map story not found: " + placementId));
    return getTreeByTaskId(placement.getTaskId(), actorEmployeeId);
  }
}
