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
import undecided.agiloom.requirementBacklog.spi.ReleaseSliceStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapPersona;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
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
    SnowflakeId storyMapId = snowflakeIdGenerator.nextIdValue();
    StoryMap storyMap =
        StoryMap.builder()
            .id(storyMapId)
            .seriesId(storyMapId)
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
    if (command.status() == StoryMapStatus.PUBLISHED
        && storyMap.getStatus() != StoryMapStatus.PUBLISHED) {
      throw new IllegalStateException(
          "Story map must be published via the publish operation");
    }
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

  /** Story Mapを公開します。公開は PO のみ可能で、初回公開時にバージョン番号「1」を設定します。 */
  public void execute(@NonNull PublishStoryMapCommand command) {
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireProductOwner(storyMap, command.actorEmployeeId());
    if (storyMap.getStatus() == StoryMapStatus.PUBLISHED) {
      throw new IllegalStateException(
          "Story map is already published: " + storyMap.getId());
    }
    LocalDateTime now = LocalDateTime.now(clock);
    storyMap.publish(command.actorEmployeeId(), now);
    storyMapRepository.save(storyMap);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.UPDATE,
        StoryMapChangeTarget.STORY_MAP,
        storyMap.getId(),
        "Story Map「" + storyMap.getMapName() + "」を公開",
        command.actorEmployeeId());
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /**
   * 公開済み Story Map の新しいバージョンを作成します。 マップ一式（Activity・Task・Story配置・Persona・Release
   * Slice・Slice割り当て）を新しい ID で複製し、 複製先は DRAFT 状態で次のバージョン番号を持ちます。変更履歴は複製しません。
   */
  public SnowflakeId execute(@NonNull CreateStoryMapVersionCommand command) {
    StoryMap source = support.requireMap(command.storyMapId());
    support.requireTeamMember(source, command.actorEmployeeId());
    if (source.getStatus() != StoryMapStatus.PUBLISHED) {
      throw new IllegalStateException(
          "Only a published story map can create a new version: " + source.getId());
    }
    LocalDateTime now = LocalDateTime.now(clock);
    String nextVersion = nextVersionOf(source.getMapVersion());
    SnowflakeId newStoryMapId = snowflakeIdGenerator.nextIdValue();
    StoryMap copy =
        StoryMap.builder()
            .id(newStoryMapId)
            .scrumTeamId(source.getScrumTeamId())
            .productId(source.getProductId())
            .seriesId(source.getSeriesId())
            .mapName(source.getMapName())
            .description(source.getDescription())
            .creatorEmployeeId(command.actorEmployeeId())
            .status(StoryMapStatus.DRAFT)
            .mapVersion(nextVersion)
            .createdAt(now)
            .updatedAt(now)
            .updatedByEmployeeId(command.actorEmployeeId())
            .build();
    copy = storyMapRepository.save(copy);
    for (StoryMapActivity activity :
        storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(source.getId())) {
      StoryMapActivity copiedActivity =
          storyMapActivityRepository.save(
              StoryMapActivity.builder()
                  .id(snowflakeIdGenerator.nextIdValue())
                  .storyMapId(copy.getId())
                  .name(activity.getName())
                  .description(activity.getDescription())
                  .personaId(activity.getPersonaId())
                  .displayOrder(activity.getDisplayOrder())
                  .createdAt(now)
                  .updatedAt(now)
                  .build());
      for (StoryMapTask task :
          storyMapTaskRepository.findByActivityIdOrderByDisplayOrderAsc(activity.getId())) {
        StoryMapTask copiedTask =
            storyMapTaskRepository.save(
                StoryMapTask.builder()
                    .id(snowflakeIdGenerator.nextIdValue())
                    .activityId(copiedActivity.getId())
                    .name(task.getName())
                    .description(task.getDescription())
                    .expectedOutcome(task.getExpectedOutcome())
                    .painPoint(task.getPainPoint())
                    .opportunity(task.getOpportunity())
                    .displayOrder(task.getDisplayOrder())
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        for (StoryMapStory placement :
            storyMapStoryRepository.findByTaskIdOrderByDisplayOrderAsc(task.getId())) {
          storyMapStoryRepository.save(
              StoryMapStory.builder()
                  .id(snowflakeIdGenerator.nextIdValue())
                  .taskId(copiedTask.getId())
                  .backlogItemId(placement.getBacklogItemId())
                  .displayOrder(placement.getDisplayOrder())
                  .createdAt(now)
                  .build());
        }
      }
    }
    for (StoryMapPersona persona :
        storyMapPersonaRepository.findByStoryMapIdOrderByCreatedAtAsc(source.getId())) {
      storyMapPersonaRepository.save(
          StoryMapPersona.builder()
              .id(snowflakeIdGenerator.nextIdValue())
              .storyMapId(copy.getId())
              .personaId(persona.getPersonaId())
              .createdAt(now)
              .build());
    }
    for (StoryMapReleaseSlice slice :
        releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(source.getId())) {
      StoryMapReleaseSlice copiedSlice =
          releaseSliceRepository.save(
              StoryMapReleaseSlice.builder()
                  .id(snowflakeIdGenerator.nextIdValue())
                  .storyMapId(copy.getId())
                  .name(slice.getName())
                  .description(slice.getDescription())
                  .displayOrder(slice.getDisplayOrder())
                  .createdAt(now)
                  .updatedAt(now)
                  .build());
      for (ReleaseSliceStory assignment :
          releaseSliceStoryRepository.findByReleaseSliceIdOrderByCreatedAtAsc(slice.getId())) {
        releaseSliceStoryRepository.save(
            ReleaseSliceStory.builder()
                .id(snowflakeIdGenerator.nextIdValue())
                .releaseSliceId(copiedSlice.getId())
                .backlogItemId(assignment.getBacklogItemId())
                .createdAt(now)
                .build());
      }
    }
    historyRecorder.record(
        source.getId(),
        StoryMapChangeType.VERSION,
        StoryMapChangeTarget.STORY_MAP,
        copy.getId(),
        "バージョン" + nextVersion + "を作成",
        command.actorEmployeeId());
    historyRecorder.record(
        copy.getId(),
        StoryMapChangeType.VERSION,
        StoryMapChangeTarget.STORY_MAP,
        source.getId(),
        "バージョン" + nextVersion + "として作成",
        command.actorEmployeeId());
    publishUpdated(copy, command.actorEmployeeId(), now);
    return copy.getId();
  }

  private String nextVersionOf(@Nullable String mapVersion) {
    if (mapVersion == null) {
      return "2";
    }
    try {
      return String.valueOf(Integer.parseInt(mapVersion) + 1);
    } catch (NumberFormatException e) {
      throw new IllegalStateException("Cannot determine the next version of: " + mapVersion);
    }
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
