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
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("StoryMapStoryCommandServiceの単体テスト（UC-BL-023 第1段）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoryMapStoryCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId OTHER_TEAM_ID = SnowflakeId.of(11L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(2000L);
  private static final SnowflakeId TASK_ID_1 = SnowflakeId.of(3000L);
  private static final SnowflakeId TASK_ID_2 = SnowflakeId.of(3001L);
  private static final SnowflakeId ITEM_ID_1 = SnowflakeId.of(4000L);
  private static final SnowflakeId ITEM_ID_2 = SnowflakeId.of(4001L);
  private static final SnowflakeId OTHER_TEAM_ITEM_ID = SnowflakeId.of(4002L);
  private static final SnowflakeId PLACEMENT_ID_1 = SnowflakeId.of(5000L);
  private static final SnowflakeId PLACEMENT_ID_2 = SnowflakeId.of(5001L);
  private static final SnowflakeId NEW_PLACEMENT_ID = SnowflakeId.of(5002L);

  @Mock private StoryMapStoryRepository storyMapStoryRepository;
  @Mock private StoryMapTaskRepository storyMapTaskRepository;
  @Mock private StoryMapActivityRepository storyMapActivityRepository;
  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private StoryMapSupport support;
  @Mock private StoryMapHistoryRecorder historyRecorder;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private StoryMapStoryCommandService service;
  private StoryMapStory placement1;
  private StoryMapStory placement2;

  private StoryMapTask task(SnowflakeId id) {
    return StoryMapTask.builder()
        .id(id)
        .activityId(ACTIVITY_ID)
        .name("行動")
        .displayOrder(0)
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

  private StoryMapStory placement(SnowflakeId id, SnowflakeId taskId, SnowflakeId itemId, int order) {
    return StoryMapStory.builder()
        .id(id)
        .taskId(taskId)
        .backlogItemId(itemId)
        .displayOrder(order)
        .createdAt(LocalDateTime.now())
        .build();
  }

  @BeforeEach
  void setUp() {
    service =
        new StoryMapStoryCommandService(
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
    StoryMapActivity activity =
        StoryMapActivity.builder()
            .id(ACTIVITY_ID)
            .storyMapId(MAP_ID)
            .name("活動")
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(storyMapActivityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));
    when(storyMapTaskRepository.findById(TASK_ID_1)).thenReturn(Optional.of(task(TASK_ID_1)));
    when(storyMapTaskRepository.findById(TASK_ID_2)).thenReturn(Optional.of(task(TASK_ID_2)));
    when(backlogItemRepository.findById(ITEM_ID_1))
        .thenReturn(Optional.of(item(ITEM_ID_1, TEAM_ID)));
    when(backlogItemRepository.findById(ITEM_ID_2))
        .thenReturn(Optional.of(item(ITEM_ID_2, TEAM_ID)));
    when(backlogItemRepository.findById(OTHER_TEAM_ITEM_ID))
        .thenReturn(Optional.of(item(OTHER_TEAM_ITEM_ID, OTHER_TEAM_ID)));
    placement1 = placement(PLACEMENT_ID_1, TASK_ID_1, ITEM_ID_1, 0);
    placement2 = placement(PLACEMENT_ID_2, TASK_ID_1, ITEM_ID_2, 1);
    when(storyMapStoryRepository.findByTaskIdOrderByDisplayOrderAsc(TASK_ID_1))
        .thenReturn(List.of(placement1, placement2));
    when(storyMapStoryRepository.findByTaskIdOrderByDisplayOrderAsc(TASK_ID_2)).thenReturn(List.of());
    when(storyMapStoryRepository.findById(PLACEMENT_ID_1)).thenReturn(Optional.of(placement1));
    when(storyMapStoryRepository.findByTaskIdAndBacklogItemId(TASK_ID_1, ITEM_ID_1))
        .thenReturn(Optional.of(placement1));
    when(storyMapStoryRepository.findByTaskIdAndBacklogItemId(TASK_ID_1, ITEM_ID_2))
        .thenReturn(Optional.of(placement2));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_PLACEMENT_ID);
    when(storyMapStoryRepository.save(any(StoryMapStory.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private PlaceStoryMapStoryCommand placeCommand(SnowflakeId taskId, SnowflakeId itemId) {
    return PlaceStoryMapStoryCommand.builder()
        .taskId(taskId)
        .backlogItemId(itemId)
        .actorEmployeeId(MEMBER_ID)
        .build();
  }

  @Test
  @DisplayName("メンバーが既存のバックログ項目をTaskに配置したとき、表示順序が末尾で配置が登録されること")
  void shouldPlaceStoryAtEnd() {
    when(storyMapStoryRepository.findByTaskIdAndBacklogItemId(TASK_ID_2, ITEM_ID_1))
        .thenReturn(Optional.empty());

    SnowflakeId id = service.execute(placeCommand(TASK_ID_2, ITEM_ID_1));

    assertThat(id).isEqualTo(NEW_PLACEMENT_ID);
    ArgumentCaptor<StoryMapStory> captor = ArgumentCaptor.forClass(StoryMapStory.class);
    verify(storyMapStoryRepository).save(captor.capture());
    assertThat(captor.getValue().getTaskId()).isEqualTo(TASK_ID_2);
    assertThat(captor.getValue().getBacklogItemId()).isEqualTo(ITEM_ID_1);
    assertThat(captor.getValue().getDisplayOrder()).isEqualTo(0);
  }

  @Test
  @DisplayName("同じ項目を同じTaskに再配置したとき、競合エラーとなり保存されないこと")
  void shouldFailWhenDuplicatePlacement() {
    assertThatThrownBy(() -> service.execute(placeCommand(TASK_ID_1, ITEM_ID_1)))
        .isInstanceOf(IllegalStateException.class);
    verify(storyMapStoryRepository, never()).save(any());
  }

  @Test
  @DisplayName("別チームの項目を配置したとき、エラーとなり保存されないこと")
  void shouldFailWhenItemBelongsToOtherTeam() {
    assertThatThrownBy(() -> service.execute(placeCommand(TASK_ID_1, OTHER_TEAM_ITEM_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(storyMapStoryRepository, never()).save(any());
  }

  @Test
  @DisplayName("同じ項目を別のTaskにも配置したとき、両方に配置されること")
  void shouldAllowSameItemInAnotherTask() {
    when(storyMapStoryRepository.findByTaskIdAndBacklogItemId(TASK_ID_2, ITEM_ID_2))
        .thenReturn(Optional.empty());

    SnowflakeId id = service.execute(placeCommand(TASK_ID_2, ITEM_ID_2));

    assertThat(id).isEqualTo(NEW_PLACEMENT_ID);
    verify(storyMapStoryRepository).save(any(StoryMapStory.class));
  }

  @Test
  @DisplayName("配置を別のTaskへ移動したとき、移動先に配置され移動先の末尾になること")
  void shouldMovePlacementToAnotherTask() {
    service.execute(
        MoveStoryMapStoryCommand.builder()
            .placementId(PLACEMENT_ID_1)
            .targetTaskId(TASK_ID_2)
            .actorEmployeeId(MEMBER_ID)
            .build());

    assertThat(placement1.getTaskId()).isEqualTo(TASK_ID_2);
    assertThat(placement1.getDisplayOrder()).isEqualTo(0);
    verify(storyMapStoryRepository).save(placement1);
  }

  @Test
  @DisplayName("配置を削除したとき、その配置だけが削除されること")
  void shouldRemovePlacement() {
    service.execute(
        RemoveStoryMapStoryCommand.builder()
            .placementId(PLACEMENT_ID_1)
            .actorEmployeeId(PO_ID)
            .build());

    verify(storyMapStoryRepository).delete(placement1);
  }

  @Test
  @DisplayName("配置を並べ替えたとき、指定順に表示順序が振り直されること")
  void shouldReorderPlacements() {
    service.execute(
        ReorderStoryMapStoriesCommand.builder()
            .taskId(TASK_ID_1)
            .placementIds(List.of(PLACEMENT_ID_2, PLACEMENT_ID_1))
            .actorEmployeeId(MEMBER_ID)
            .build());

    assertThat(placement2.getDisplayOrder()).isEqualTo(0);
    assertThat(placement1.getDisplayOrder()).isEqualTo(1);
  }
}
