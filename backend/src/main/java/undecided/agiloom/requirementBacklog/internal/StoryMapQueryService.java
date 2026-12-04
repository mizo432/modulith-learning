package undecided.agiloom.requirementBacklog.internal;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.ReleaseSliceStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeHistory;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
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
  private final StoryMapReleaseSliceRepository releaseSliceRepository;
  private final ReleaseSliceStoryRepository releaseSliceStoryRepository;
  private final StoryMapChangeHistoryRepository changeHistoryRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final StoryMapSupport support;

  StoryMapQueryService(
      @NonNull StoryMapRepository storyMapRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapPersonaRepository storyMapPersonaRepository,
      @NonNull StoryMapReleaseSliceRepository releaseSliceRepository,
      @NonNull ReleaseSliceStoryRepository releaseSliceStoryRepository,
      @NonNull StoryMapChangeHistoryRepository changeHistoryRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull StoryMapSupport support) {
    this.storyMapRepository = storyMapRepository;
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.storyMapPersonaRepository = storyMapPersonaRepository;
    this.releaseSliceRepository = releaseSliceRepository;
    this.releaseSliceStoryRepository = releaseSliceStoryRepository;
    this.changeHistoryRepository = changeHistoryRepository;
    this.backlogItemRepository = backlogItemRepository;
    this.support = support;
  }

  /** マップの変更履歴を変更日時の新しい順に取得します。参照権限が必要です。 */
  public List<StoryMapChangeHistory> getChangeHistories(
      @NonNull SnowflakeId storyMapId, @NonNull SnowflakeId actorEmployeeId) {
    StoryMap storyMap = support.requireMap(storyMapId);
    support.requireViewer(storyMap, actorEmployeeId);
    return changeHistoryRepository.findByStoryMapIdOrderByChangedAtDescIdDesc(storyMapId);
  }

  /** チームのStory Map一覧を作成順で取得します。参照権限が必要です。 */
  /** 同じ系列の Story Map をバージョン番号の昇順で返します（第4段 #1127）。 */
  public List<StoryMap> getVersions(
      @NonNull SnowflakeId storyMapId, @NonNull SnowflakeId actorEmployeeId) {
    StoryMap storyMap = support.requireMap(storyMapId);
    support.requireViewer(storyMap, actorEmployeeId);
    SnowflakeId seriesId =
        storyMap.getSeriesId() != null ? storyMap.getSeriesId() : storyMap.getId();
    List<StoryMap> versions =
        new java.util.ArrayList<>(
            storyMapRepository.findBySeriesIdOrderByCreatedAtAsc(seriesId));
    versions.sort(
        java.util.Comparator.comparingInt(m -> versionNumberOf(m.getMapVersion())));
    return versions;
  }

  private int versionNumberOf(@Nullable String mapVersion) {
    if (mapVersion == null) {
      return 0;
    }
    try {
      return Integer.parseInt(mapVersion);
    } catch (NumberFormatException e) {
      return Integer.MAX_VALUE;
    }
  }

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
    List<StoryMapReleaseSlice> slices =
        releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMapId);
    List<SnowflakeId> sliceIds = slices.stream().map(StoryMapReleaseSlice::getId).toList();
    List<ReleaseSliceStory> assignments =
        sliceIds.isEmpty() ? List.of() : releaseSliceStoryRepository.findByReleaseSliceIdIn(sliceIds);
    List<SnowflakeId> missingItemIds =
        assignments.stream()
            .map(ReleaseSliceStory::getBacklogItemId)
            .distinct()
            .filter(itemId -> !itemsById.containsKey(itemId))
            .toList();
    if (!missingItemIds.isEmpty()) {
      backlogItemRepository
          .findAllById(missingItemIds)
          .forEach(item -> itemsById.put(item.getId(), item));
    }
    Map<SnowflakeId, List<ReleaseSliceStory>> assignmentsBySlice =
        assignments.stream().collect(Collectors.groupingBy(ReleaseSliceStory::getReleaseSliceId));
    List<StoryMapTreeData.SliceNode> sliceNodes =
        slices.stream()
            .map(
                slice ->
                    new StoryMapTreeData.SliceNode(
                        slice,
                        assignmentsBySlice.getOrDefault(slice.getId(), List.of()).stream()
                            .sorted(Comparator.comparing(ReleaseSliceStory::getCreatedAt))
                            .filter(a -> itemsById.containsKey(a.getBacklogItemId()))
                            .map(
                                a ->
                                    new StoryMapTreeData.AssignedStoryNode(
                                        a,
                                        Objects.requireNonNull(
                                            itemsById.get(a.getBacklogItemId()))))
                            .toList()))
            .toList();
    return new StoryMapTreeData(
        storyMap,
        storyMapPersonaRepository.findByStoryMapIdOrderByCreatedAtAsc(storyMapId),
        activityNodes,
        sliceNodes);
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

  /** Release SliceをIDで取得します。存在しない場合は例外をスローします。 */
  public StoryMapReleaseSlice findReleaseSliceById(@NonNull SnowflakeId sliceId) {
    return releaseSliceRepository
        .findById(sliceId)
        .orElseThrow(
            () -> new IllegalArgumentException("Story map release slice not found: " + sliceId));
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

  /** Release SliceからそのStory Mapのツリーを取得します。参照権限が必要です。 */
  public StoryMapTreeData getTreeBySliceId(
      @NonNull SnowflakeId sliceId, @NonNull SnowflakeId actorEmployeeId) {
    StoryMapReleaseSlice slice = findReleaseSliceById(sliceId);
    return getTree(slice.getStoryMapId(), actorEmployeeId);
  }

  /** 割り当てからそのStory Mapのツリーを取得します。参照権限が必要です。 */
  public StoryMapTreeData getTreeByAssignmentId(
      @NonNull SnowflakeId assignmentId, @NonNull SnowflakeId actorEmployeeId) {
    ReleaseSliceStory assignment =
        releaseSliceStoryRepository
            .findById(assignmentId)
            .orElseThrow(
                () ->
                    new IllegalArgumentException("Release slice story not found: " + assignmentId));
    return getTreeBySliceId(assignment.getReleaseSliceId(), actorEmployeeId);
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
