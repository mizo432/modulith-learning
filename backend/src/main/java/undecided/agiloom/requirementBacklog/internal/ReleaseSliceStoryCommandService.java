package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.ReleaseSliceStory;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.agiloom.requirementBacklog.spi.StoryMapUpdated;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Release Slice Story（割り当て）コマンドサービス（UC-BL-023 第2段）。
 *
 * <p>Storyの割り当て・移動・解除を扱います。1つのStoryは同じStory Map内で最大1つのSliceにのみ
 * 所属し、別のSliceへの割り当ては付け替えとして扱います。割り当ては、そのマップに配置済みの
 * Storyのみ可能です（いずれも2026-12-04の設計判断）。編集はチームメンバーのみ可能です。
 */
@Service
@Transactional
class ReleaseSliceStoryCommandService {

  private final ReleaseSliceStoryRepository releaseSliceStoryRepository;
  private final StoryMapReleaseSliceRepository releaseSliceRepository;
  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapActivityRepository storyMapActivityRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final StoryMapSupport support;
  private final StoryMapHistoryRecorder historyRecorder;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  ReleaseSliceStoryCommandService(
      @NonNull ReleaseSliceStoryRepository releaseSliceStoryRepository,
      @NonNull StoryMapReleaseSliceRepository releaseSliceRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull StoryMapSupport support,
      @NonNull StoryMapHistoryRecorder historyRecorder,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.releaseSliceStoryRepository = releaseSliceStoryRepository;
    this.releaseSliceRepository = releaseSliceRepository;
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

  /**
   * 配置済みのStoryをRelease Sliceへ割り当てます。 別のSliceに所属している場合は付け替え（移動）になります。
   */
  public SnowflakeId execute(@NonNull AssignReleaseSliceStoryCommand command) {
    StoryMapReleaseSlice slice = requireSlice(command.sliceId());
    StoryMap storyMap = support.requireMap(slice.getStoryMapId());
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
    if (!isPlacedInMap(storyMap.getId(), item.getId())) {
      throw new IllegalArgumentException("Backlog item is not placed in the story map");
    }
    List<SnowflakeId> sliceIds =
        releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMap.getId()).stream()
            .map(StoryMapReleaseSlice::getId)
            .toList();
    Optional<ReleaseSliceStory> existing =
        releaseSliceStoryRepository.findByReleaseSliceIdInAndBacklogItemId(sliceIds, item.getId());
    LocalDateTime now = LocalDateTime.now(clock);
    if (existing.isPresent()) {
      ReleaseSliceStory assignment = existing.get();
      if (assignment.getReleaseSliceId().equals(slice.getId())) {
        throw new IllegalStateException("Backlog item is already assigned to the release slice");
      }
      assignment.moveTo(slice.getId());
      releaseSliceStoryRepository.save(assignment);
      historyRecorder.record(
          storyMap.getId(),
          StoryMapChangeType.UPDATE,
          StoryMapChangeTarget.RELEASE_SLICE_STORY,
          assignment.getId(),
          "Story「" + item.getTitle() + "」をRelease Slice「" + slice.getName() + "」へ付け替え",
          command.actorEmployeeId());
      support.touchMap(storyMap, command.actorEmployeeId(), now);
      publishUpdated(storyMap, command.actorEmployeeId(), now);
      return assignment.getId();
    }
    ReleaseSliceStory assignment =
        ReleaseSliceStory.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .releaseSliceId(slice.getId())
            .backlogItemId(item.getId())
            .createdAt(now)
            .build();
    assignment = releaseSliceStoryRepository.save(assignment);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.CREATE,
        StoryMapChangeTarget.RELEASE_SLICE_STORY,
        assignment.getId(),
        "Story「" + item.getTitle() + "」をRelease Slice「" + slice.getName() + "」へ割り当て",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
    return assignment.getId();
  }

  /** 割り当てを別のRelease Sliceへ移動します。 */
  public void execute(@NonNull MoveReleaseSliceStoryCommand command) {
    ReleaseSliceStory assignment = requireAssignment(command.assignmentId());
    StoryMapReleaseSlice sourceSlice = requireSlice(assignment.getReleaseSliceId());
    StoryMap storyMap = support.requireMap(sourceSlice.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    StoryMapReleaseSlice targetSlice = requireSlice(command.targetSliceId());
    if (!targetSlice.getStoryMapId().equals(storyMap.getId())) {
      throw new IllegalArgumentException("Target release slice belongs to another story map");
    }
    if (targetSlice.getId().equals(sourceSlice.getId())) {
      throw new IllegalStateException("Backlog item is already assigned to the release slice");
    }
    assignment.moveTo(targetSlice.getId());
    releaseSliceStoryRepository.save(assignment);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.UPDATE,
        StoryMapChangeTarget.RELEASE_SLICE_STORY,
        assignment.getId(),
        "割り当てをRelease Slice「" + targetSlice.getName() + "」へ移動",
        command.actorEmployeeId());
    LocalDateTime now = LocalDateTime.now(clock);
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** 割り当てを解除します。バックログ項目自体は削除しません。 */
  public void execute(@NonNull RemoveReleaseSliceStoryCommand command) {
    ReleaseSliceStory assignment = requireAssignment(command.assignmentId());
    StoryMapReleaseSlice slice = requireSlice(assignment.getReleaseSliceId());
    StoryMap storyMap = support.requireMap(slice.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.DELETE,
        StoryMapChangeTarget.RELEASE_SLICE_STORY,
        assignment.getId(),
        "割り当てを解除",
        command.actorEmployeeId());
    releaseSliceStoryRepository.delete(assignment);
    LocalDateTime now = LocalDateTime.now(clock);
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  private boolean isPlacedInMap(SnowflakeId storyMapId, SnowflakeId backlogItemId) {
    List<SnowflakeId> activityIds =
        storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMapId).stream()
            .map(StoryMapActivity::getId)
            .toList();
    if (activityIds.isEmpty()) {
      return false;
    }
    List<SnowflakeId> taskIds =
        storyMapTaskRepository.findByActivityIdIn(activityIds).stream()
            .map(StoryMapTask::getId)
            .toList();
    if (taskIds.isEmpty()) {
      return false;
    }
    return storyMapStoryRepository.findByTaskIdIn(taskIds).stream()
        .map(StoryMapStory::getBacklogItemId)
        .anyMatch(backlogItemId::equals);
  }

  private StoryMapReleaseSlice requireSlice(SnowflakeId sliceId) {
    return releaseSliceRepository
        .findById(sliceId)
        .orElseThrow(
            () -> new IllegalArgumentException("Story map release slice not found: " + sliceId));
  }

  private ReleaseSliceStory requireAssignment(SnowflakeId assignmentId) {
    return releaseSliceStoryRepository
        .findById(assignmentId)
        .orElseThrow(
            () -> new IllegalArgumentException("Release slice story not found: " + assignmentId));
  }

  private void publishUpdated(StoryMap storyMap, SnowflakeId actorEmployeeId, LocalDateTime now) {
    eventPublisher.publishEvent(
        new StoryMapUpdated(storyMap.getId(), storyMap.getScrumTeamId(), actorEmployeeId, now));
  }
}
