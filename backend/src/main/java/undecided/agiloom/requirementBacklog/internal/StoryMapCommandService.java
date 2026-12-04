package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.agiloom.requirementBacklog.spi.StoryMapUpdated;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Story Mapコマンドサービス（UC-BL-023 第1段）。
 *
 * <p>マップの作成・更新・削除を扱います。作成と編集はチームメンバーのみ可能です。
 * 変更のたびに EVT-BL-022「Story Mapが更新された」を発行します。
 */
@Service
@Transactional
class StoryMapCommandService {

  private final StoryMapRepository storyMapRepository;
  private final StoryMapActivityRepository storyMapActivityRepository;
  private final StoryMapTaskRepository storyMapTaskRepository;
  private final StoryMapStoryRepository storyMapStoryRepository;
  private final StoryMapPersonaRepository storyMapPersonaRepository;
  private final StoryMapReleaseSliceRepository releaseSliceRepository;
  private final ReleaseSliceStoryRepository releaseSliceStoryRepository;
  private final StoryMapSupport support;
  private final StoryMapHistoryRecorder historyRecorder;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapCommandService(
      @NonNull StoryMapRepository storyMapRepository,
      @NonNull StoryMapActivityRepository storyMapActivityRepository,
      @NonNull StoryMapTaskRepository storyMapTaskRepository,
      @NonNull StoryMapStoryRepository storyMapStoryRepository,
      @NonNull StoryMapPersonaRepository storyMapPersonaRepository,
      @NonNull StoryMapReleaseSliceRepository releaseSliceRepository,
      @NonNull ReleaseSliceStoryRepository releaseSliceStoryRepository,
      @NonNull StoryMapSupport support,
      @NonNull StoryMapHistoryRecorder historyRecorder,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapRepository = storyMapRepository;
    this.storyMapActivityRepository = storyMapActivityRepository;
    this.storyMapTaskRepository = storyMapTaskRepository;
    this.storyMapStoryRepository = storyMapStoryRepository;
    this.storyMapPersonaRepository = storyMapPersonaRepository;
    this.releaseSliceRepository = releaseSliceRepository;
    this.releaseSliceStoryRepository = releaseSliceStoryRepository;
    this.support = support;
    this.historyRecorder = historyRecorder;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** Story Mapを作成します。初期状態は DRAFT です。 */
  public SnowflakeId execute(@NonNull CreateStoryMapCommand command) {
    validateMapName(command.mapName());
    validateDescription(command.description());
    ScrumTeamSubset team = support.requireTeam(command.scrumTeamId());
    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException("Only team members can create a story map");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    StoryMap storyMap =
        StoryMap.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .scrumTeamId(command.scrumTeamId())
            .productId(command.productId())
            .mapName(command.mapName())
            .description(command.description())
            .creatorEmployeeId(command.actorEmployeeId())
            .status(StoryMapStatus.DRAFT)
            .createdAt(now)
            .updatedAt(now)
            .updatedByEmployeeId(command.actorEmployeeId())
            .build();
    storyMap = storyMapRepository.save(storyMap);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.CREATE,
        StoryMapChangeTarget.STORY_MAP,
        storyMap.getId(),
        "Story Map「" + storyMap.getMapName() + "」を作成",
        command.actorEmployeeId());
    publishUpdated(storyMap, command.actorEmployeeId(), now);
    return storyMap.getId();
  }

  /** Story Mapの名称・説明・状態を更新します。 */
  public void execute(@NonNull UpdateStoryMapCommand command) {
    validateMapName(command.mapName());
    validateDescription(command.description());
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    LocalDateTime now = LocalDateTime.now(clock);
    storyMap.update(
        command.mapName(),
        command.description(),
        command.status(),
        command.actorEmployeeId(),
        now);
    storyMapRepository.save(storyMap);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.UPDATE,
        StoryMapChangeTarget.STORY_MAP,
        storyMap.getId(),
        "Story Map「" + storyMap.getMapName() + "」を更新",
        command.actorEmployeeId());
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** Story Mapを配下のActivity・Task・配置・Release Sliceごと削除します。 */
  public void execute(@NonNull DeleteStoryMapCommand command) {
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    List<StoryMapActivity> activities =
        storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMap.getId());
    List<SnowflakeId> activityIds = activities.stream().map(StoryMapActivity::getId).toList();
    if (!activityIds.isEmpty()) {
      List<StoryMapTask> tasks = storyMapTaskRepository.findByActivityIdIn(activityIds);
      List<SnowflakeId> taskIds = tasks.stream().map(StoryMapTask::getId).toList();
      if (!taskIds.isEmpty()) {
        storyMapStoryRepository.deleteByTaskIdIn(taskIds);
      }
      storyMapTaskRepository.deleteByActivityIdIn(activityIds);
    }
    List<StoryMapReleaseSlice> slices =
        releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMap.getId());
    List<SnowflakeId> sliceIds = slices.stream().map(StoryMapReleaseSlice::getId).toList();
    if (!sliceIds.isEmpty()) {
      releaseSliceStoryRepository.deleteByReleaseSliceIdIn(sliceIds);
    }
    releaseSliceRepository.deleteByStoryMapId(storyMap.getId());
    storyMapActivityRepository.deleteByStoryMapId(storyMap.getId());
    storyMapPersonaRepository.deleteByStoryMapId(storyMap.getId());
    historyRecorder.deleteAllOfMap(storyMap.getId());
    storyMapRepository.delete(storyMap);
    publishUpdated(storyMap, command.actorEmployeeId(), LocalDateTime.now(clock));
  }

  private void validateMapName(String mapName) {
    if (mapName.isBlank()) {
      throw new IllegalArgumentException("Story map name must not be empty");
    }
    if (mapName.length() > StoryMap.MAP_NAME_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Story map name must not exceed " + StoryMap.MAP_NAME_MAX_LENGTH + " characters");
    }
  }

  private void validateDescription(@Nullable String description) {
    if (description != null && description.length() > StoryMap.DESCRIPTION_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Story map description must not exceed "
              + StoryMap.DESCRIPTION_MAX_LENGTH
              + " characters");
    }
  }

  private void publishUpdated(StoryMap storyMap, SnowflakeId actorEmployeeId, LocalDateTime now) {
    eventPublisher.publishEvent(
        new StoryMapUpdated(storyMap.getId(), storyMap.getScrumTeamId(), actorEmployeeId, now));
  }
}
