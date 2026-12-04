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
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
import undecided.agiloom.requirementBacklog.spi.StoryMapUpdated;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Story Map Release Sliceコマンドサービス（UC-BL-023 第2段）。
 *
 * <p>Release Sliceの追加・更新・削除・並べ替えを扱います。編集はチームメンバーのみ可能です。
 */
@Service
@Transactional
class StoryMapReleaseSliceCommandService {

  private final StoryMapReleaseSliceRepository releaseSliceRepository;
  private final ReleaseSliceStoryRepository releaseSliceStoryRepository;
  private final StoryMapSupport support;
  private final StoryMapHistoryRecorder historyRecorder;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapReleaseSliceCommandService(
      @NonNull StoryMapReleaseSliceRepository releaseSliceRepository,
      @NonNull ReleaseSliceStoryRepository releaseSliceStoryRepository,
      @NonNull StoryMapSupport support,
      @NonNull StoryMapHistoryRecorder historyRecorder,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.releaseSliceRepository = releaseSliceRepository;
    this.releaseSliceStoryRepository = releaseSliceStoryRepository;
    this.support = support;
    this.historyRecorder = historyRecorder;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** Release Sliceを追加します。表示順序は末尾です。 */
  public SnowflakeId execute(@NonNull AddStoryMapReleaseSliceCommand command) {
    validateName(command.name());
    validateDescription(command.description());
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    List<StoryMapReleaseSlice> existing =
        releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMap.getId());
    int nextOrder =
        existing.stream().mapToInt(StoryMapReleaseSlice::getDisplayOrder).max().orElse(-1) + 1;
    LocalDateTime now = LocalDateTime.now(clock);
    StoryMapReleaseSlice slice =
        StoryMapReleaseSlice.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .storyMapId(storyMap.getId())
            .name(command.name())
            .description(command.description())
            .displayOrder(nextOrder)
            .createdAt(now)
            .updatedAt(now)
            .build();
    slice = releaseSliceRepository.save(slice);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.CREATE,
        StoryMapChangeTarget.RELEASE_SLICE,
        slice.getId(),
        "Release Slice「" + slice.getName() + "」を作成",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
    return slice.getId();
  }

  /** Release Sliceの名称・説明を更新します。 */
  public void execute(@NonNull UpdateStoryMapReleaseSliceCommand command) {
    validateName(command.name());
    validateDescription(command.description());
    StoryMapReleaseSlice slice = requireSlice(command.sliceId());
    StoryMap storyMap = support.requireMap(slice.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    LocalDateTime now = LocalDateTime.now(clock);
    slice.update(command.name(), command.description(), now);
    releaseSliceRepository.save(slice);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.UPDATE,
        StoryMapChangeTarget.RELEASE_SLICE,
        slice.getId(),
        "Release Slice「" + slice.getName() + "」を更新",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** Release Sliceを配下の割り当てごと削除します。 */
  public void execute(@NonNull DeleteStoryMapReleaseSliceCommand command) {
    StoryMapReleaseSlice slice = requireSlice(command.sliceId());
    StoryMap storyMap = support.requireMap(slice.getStoryMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    releaseSliceStoryRepository.deleteByReleaseSliceId(slice.getId());
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.DELETE,
        StoryMapChangeTarget.RELEASE_SLICE,
        slice.getId(),
        "Release Slice「" + slice.getName() + "」を削除",
        command.actorEmployeeId());
    releaseSliceRepository.delete(slice);
    LocalDateTime now = LocalDateTime.now(clock);
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** Release Sliceを指定順に並べ替えます。ID集合が既存と一致しない場合はエラーです。 */
  public void execute(@NonNull ReorderStoryMapReleaseSlicesCommand command) {
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    List<StoryMapReleaseSlice> existing =
        releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(storyMap.getId());
    Map<SnowflakeId, StoryMapReleaseSlice> byId =
        existing.stream()
            .collect(Collectors.toMap(StoryMapReleaseSlice::getId, Function.identity()));
    if (byId.size() != command.sliceIds().size()
        || !byId.keySet().equals(new HashSet<>(command.sliceIds()))) {
      throw new IllegalArgumentException("Reorder ids must match existing release slices");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    for (int i = 0; i < command.sliceIds().size(); i++) {
      StoryMapReleaseSlice slice = Objects.requireNonNull(byId.get(command.sliceIds().get(i)));
      slice.changeDisplayOrder(i, now);
      releaseSliceRepository.save(slice);
    }
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.REORDER,
        StoryMapChangeTarget.RELEASE_SLICE,
        null,
        "Release Sliceを並べ替え",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  private StoryMapReleaseSlice requireSlice(SnowflakeId sliceId) {
    return releaseSliceRepository
        .findById(sliceId)
        .orElseThrow(
            () -> new IllegalArgumentException("Story map release slice not found: " + sliceId));
  }

  private void validateName(String name) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Story map release slice name must not be empty");
    }
    if (name.length() > StoryMapReleaseSlice.NAME_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Story map release slice name must not exceed "
              + StoryMapReleaseSlice.NAME_MAX_LENGTH
              + " characters");
    }
  }

  private void validateDescription(@Nullable String description) {
    if (description != null && description.length() > StoryMapReleaseSlice.DESCRIPTION_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Story map release slice description must not exceed "
              + StoryMapReleaseSlice.DESCRIPTION_MAX_LENGTH
              + " characters");
    }
  }

  private void publishUpdated(StoryMap storyMap, SnowflakeId actorEmployeeId, LocalDateTime now) {
    eventPublisher.publishEvent(
        new StoryMapUpdated(storyMap.getId(), storyMap.getScrumTeamId(), actorEmployeeId, now));
  }
}
