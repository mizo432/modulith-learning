package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.ReleaseSliceStory;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("ReleaseSliceStoryCommandServiceの単体テスト（UC-BL-023 第2段）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReleaseSliceStoryCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId OTHER_TEAM_ID = SnowflakeId.of(11L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final SnowflakeId OTHER_MAP_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(2000L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(3000L);
  private static final SnowflakeId ITEM_ID_1 = SnowflakeId.of(4000L);
  private static final SnowflakeId ITEM_ID_2 = SnowflakeId.of(4001L);
  private static final SnowflakeId OTHER_TEAM_ITEM_ID = SnowflakeId.of(4002L);
  private static final SnowflakeId SLICE_ID_1 = SnowflakeId.of(6000L);
  private static final SnowflakeId SLICE_ID_2 = SnowflakeId.of(6001L);
  private static final SnowflakeId OTHER_MAP_SLICE_ID = SnowflakeId.of(6002L);
  private static final SnowflakeId ASSIGNMENT_ID_1 = SnowflakeId.of(7000L);
  private static final SnowflakeId NEW_ASSIGNMENT_ID = SnowflakeId.of(7001L);

  @Mock private ReleaseSliceStoryRepository releaseSliceStoryRepository;
  @Mock private StoryMapReleaseSliceRepository releaseSliceRepository;
  @Mock private StoryMapStoryRepository storyMapStoryRepository;
  @Mock private StoryMapTaskRepository storyMapTaskRepository;
  @Mock private StoryMapActivityRepository storyMapActivityRepository;
  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private StoryMapSupport support;
  @Mock private StoryMapHistoryRecorder historyRecorder;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private ReleaseSliceStoryCommandService service;
  private StoryMapReleaseSlice slice1;
  private StoryMapReleaseSlice slice2;
  private ReleaseSliceStory assignment1;

  private StoryMapReleaseSlice slice(SnowflakeId id, SnowflakeId mapId, String name, int order) {
    return StoryMapReleaseSlice.builder()
        .id(id)
        .storyMapId(mapId)
        .name(name)
        .displayOrder(order)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private BacklogItem item(SnowflakeId id, SnowflakeId teamId) {
    return BacklogItem.builder()
        .id(id)
        .title("ストーリー")
        .scrumTeamId(teamId)
        .creatorEmployeeId(PO_ID)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  @BeforeEach
  void setUp() {
    service =
        new ReleaseSliceStoryCommandService(
            releaseSliceStoryRepository,
            releaseSliceRepository,
            storyMapStoryRepository,
            storyMapTaskRepository,
            storyMapActivityRepository,
            backlogItemRepository,
            support,
            historyRecorder,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    StoryMap map =
        StoryMap.builder()
            .id(MAP_ID)
            .scrumTeamId(TEAM_ID)
            .productId(PRODUCT_ID)
            .mapName("マップ")
            .creatorEmployeeId(PO_ID)
            .status(StoryMapStatus.DRAFT)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(support.requireMap(MAP_ID)).thenReturn(map);
    slice1 = slice(SLICE_ID_1, MAP_ID, "MVP", 0);
    slice2 = slice(SLICE_ID_2, MAP_ID, "第2リリース", 1);
    when(releaseSliceRepository.findById(SLICE_ID_1)).thenReturn(Optional.of(slice1));
    when(releaseSliceRepository.findById(SLICE_ID_2)).thenReturn(Optional.of(slice2));
    when(releaseSliceRepository.findById(OTHER_MAP_SLICE_ID))
        .thenReturn(Optional.of(slice(OTHER_MAP_SLICE_ID, OTHER_MAP_ID, "他マップ", 0)));
    when(releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
        .thenReturn(List.of(slice1, slice2));
    StoryMapActivity activity =
        StoryMapActivity.builder()
            .id(ACTIVITY_ID)
            .storyMapId(MAP_ID)
            .name("活動")
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
        .thenReturn(List.of(activity));
    StoryMapTask task =
        StoryMapTask.builder()
            .id(TASK_ID)
            .activityId(ACTIVITY_ID)
            .name("行動")
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(storyMapTaskRepository.findByActivityIdIn(List.of(ACTIVITY_ID))).thenReturn(List.of(task));
    StoryMapStory placement =
        StoryMapStory.builder()
            .id(SnowflakeId.of(5000L))
            .taskId(TASK_ID)
            .backlogItemId(ITEM_ID_1)
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .build();
    when(storyMapStoryRepository.findByTaskIdIn(List.of(TASK_ID))).thenReturn(List.of(placement));
    when(backlogItemRepository.findById(ITEM_ID_1)).thenReturn(Optional.of(item(ITEM_ID_1, TEAM_ID)));
    when(backlogItemRepository.findById(ITEM_ID_2)).thenReturn(Optional.of(item(ITEM_ID_2, TEAM_ID)));
    when(backlogItemRepository.findById(OTHER_TEAM_ITEM_ID))
        .thenReturn(Optional.of(item(OTHER_TEAM_ITEM_ID, OTHER_TEAM_ID)));
    assignment1 =
        ReleaseSliceStory.builder()
            .id(ASSIGNMENT_ID_1)
            .releaseSliceId(SLICE_ID_1)
            .backlogItemId(ITEM_ID_1)
            .createdAt(LocalDateTime.now())
            .build();
    when(releaseSliceStoryRepository.findById(ASSIGNMENT_ID_1)).thenReturn(Optional.of(assignment1));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ASSIGNMENT_ID);
    when(releaseSliceStoryRepository.save(any(ReleaseSliceStory.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private AssignReleaseSliceStoryCommand assignCommand(SnowflakeId sliceId, SnowflakeId itemId) {
    return AssignReleaseSliceStoryCommand.builder()
        .sliceId(sliceId)
        .backlogItemId(itemId)
        .actorEmployeeId(MEMBER_ID)
        .build();
  }

  @Test
  @DisplayName("配置済みのStoryをSliceへ割り当てたとき、割り当てが登録されること")
  void shouldAssignPlacedStory() {
    when(releaseSliceStoryRepository.findByReleaseSliceIdInAndBacklogItemId(
            List.of(SLICE_ID_1, SLICE_ID_2), ITEM_ID_1))
        .thenReturn(Optional.empty());

    SnowflakeId id = service.execute(assignCommand(SLICE_ID_2, ITEM_ID_1));

    assertThat(id).isEqualTo(NEW_ASSIGNMENT_ID);
    ArgumentCaptor<ReleaseSliceStory> captor = ArgumentCaptor.forClass(ReleaseSliceStory.class);
    verify(releaseSliceStoryRepository).save(captor.capture());
    assertThat(captor.getValue().getReleaseSliceId()).isEqualTo(SLICE_ID_2);
    assertThat(captor.getValue().getBacklogItemId()).isEqualTo(ITEM_ID_1);
  }

  @Test
  @DisplayName("別のSliceに所属するStoryを割り当てたとき、付け替え（移動）になること")
  void shouldReassignStoryFromAnotherSlice() {
    when(releaseSliceStoryRepository.findByReleaseSliceIdInAndBacklogItemId(
            List.of(SLICE_ID_1, SLICE_ID_2), ITEM_ID_1))
        .thenReturn(Optional.of(assignment1));

    SnowflakeId id = service.execute(assignCommand(SLICE_ID_2, ITEM_ID_1));

    assertThat(id).isEqualTo(ASSIGNMENT_ID_1);
    assertThat(assignment1.getReleaseSliceId()).isEqualTo(SLICE_ID_2);
    verify(releaseSliceStoryRepository).save(assignment1);
  }

  @Test
  @DisplayName("同じSliceへ再割り当てしたとき、競合エラーとなり保存されないこと")
  void shouldFailWhenAlreadyAssignedToSameSlice() {
    when(releaseSliceStoryRepository.findByReleaseSliceIdInAndBacklogItemId(
            List.of(SLICE_ID_1, SLICE_ID_2), ITEM_ID_1))
        .thenReturn(Optional.of(assignment1));

    assertThatThrownBy(() -> service.execute(assignCommand(SLICE_ID_1, ITEM_ID_1)))
        .isInstanceOf(IllegalStateException.class);
    verify(releaseSliceStoryRepository, never()).save(any());
  }

  @Test
  @DisplayName("マップに配置されていないStoryを割り当てたとき、エラーとなり保存されないこと")
  void shouldFailWhenStoryNotPlacedInMap() {
    assertThatThrownBy(() -> service.execute(assignCommand(SLICE_ID_1, ITEM_ID_2)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(releaseSliceStoryRepository, never()).save(any());
  }

  @Test
  @DisplayName("別チームのStoryを割り当てたとき、エラーとなり保存されないこと")
  void shouldFailWhenItemBelongsToOtherTeam() {
    assertThatThrownBy(() -> service.execute(assignCommand(SLICE_ID_1, OTHER_TEAM_ITEM_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(releaseSliceStoryRepository, never()).save(any());
  }

  @Test
  @DisplayName("割り当てを別のSliceへ移動したとき、所属が変わること")
  void shouldMoveAssignmentToAnotherSlice() {
    service.execute(
        MoveReleaseSliceStoryCommand.builder()
            .assignmentId(ASSIGNMENT_ID_1)
            .targetSliceId(SLICE_ID_2)
            .actorEmployeeId(MEMBER_ID)
            .build());

    assertThat(assignment1.getReleaseSliceId()).isEqualTo(SLICE_ID_2);
    verify(releaseSliceStoryRepository).save(assignment1);
  }

  @Test
  @DisplayName("別のマップのSliceへ移動したとき、エラーとなること")
  void shouldFailWhenTargetSliceBelongsToAnotherMap() {
    assertThatThrownBy(
            () ->
                service.execute(
                    MoveReleaseSliceStoryCommand.builder()
                        .assignmentId(ASSIGNMENT_ID_1)
                        .targetSliceId(OTHER_MAP_SLICE_ID)
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("割り当てを解除したとき、その割り当てだけが削除されること")
  void shouldRemoveAssignment() {
    service.execute(
        RemoveReleaseSliceStoryCommand.builder()
            .assignmentId(ASSIGNMENT_ID_1)
            .actorEmployeeId(PO_ID)
            .build());

    verify(releaseSliceStoryRepository).delete(assignment1);
  }
}
