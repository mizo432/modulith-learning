package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.ReleaseSliceStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeHistory;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("StoryMapQueryServiceの単体テスト（UC-BL-023 第1段）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoryMapQueryServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(700L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(2000L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(3000L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(4000L);
  private static final SnowflakeId PLACEMENT_ID = SnowflakeId.of(5000L);
  private static final SnowflakeId SLICE_ID = SnowflakeId.of(6000L);
  private static final SnowflakeId ASSIGNMENT_ID = SnowflakeId.of(7000L);

  @Mock private StoryMapRepository storyMapRepository;
  @Mock private StoryMapActivityRepository storyMapActivityRepository;
  @Mock private StoryMapTaskRepository storyMapTaskRepository;
  @Mock private StoryMapStoryRepository storyMapStoryRepository;
  @Mock private StoryMapPersonaRepository storyMapPersonaRepository;
  @Mock private StoryMapReleaseSliceRepository releaseSliceRepository;
  @Mock private ReleaseSliceStoryRepository releaseSliceStoryRepository;
  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private StoryMapChangeHistoryRepository changeHistoryRepository;
  @Mock private StoryMapSupport support;

  private StoryMapQueryService service;
  private StoryMap map;

  @BeforeEach
  void setUp() {
    service =
        new StoryMapQueryService(
            storyMapRepository,
            storyMapActivityRepository,
            storyMapTaskRepository,
            storyMapStoryRepository,
            storyMapPersonaRepository,
            releaseSliceRepository,
            releaseSliceStoryRepository,
            changeHistoryRepository,
            backlogItemRepository,
            support);
    map =
        StoryMap.builder()
            .id(MAP_ID)
            .scrumTeamId(TEAM_ID)
            .productId(PRODUCT_ID)
            .mapName("購入体験マップ")
            .creatorEmployeeId(PO_ID)
            .status(StoryMapStatus.DRAFT)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .poEmployeeId(PO_ID)
            .stakeholderEmployeeIds(List.of(STAKEHOLDER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(support.requireTeam(TEAM_ID)).thenReturn(team);
    when(support.requireMap(MAP_ID)).thenReturn(map);
    when(storyMapRepository.findByScrumTeamIdOrderByCreatedAtAsc(TEAM_ID)).thenReturn(List.of(map));
    when(storyMapPersonaRepository.findByStoryMapIdOrderByCreatedAtAsc(MAP_ID)).thenReturn(List.of());
  }

  @Test
  @DisplayName("チームのマップ一覧を取得したとき、作成順に返ること")
  void shouldListMaps() {
    List<StoryMap> maps = service.findMaps(TEAM_ID, STAKEHOLDER_ID);

    assertThat(maps).containsExactly(map);
  }

  @Test
  @DisplayName("マップのツリーを取得したとき、Activity・Task・配置が表示順に並び項目情報が解決されていること")
  void shouldGetTreeWithResolvedItems() {
    StoryMapActivity activity =
        StoryMapActivity.builder()
            .id(ACTIVITY_ID)
            .storyMapId(MAP_ID)
            .name("探す")
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    StoryMapTask task =
        StoryMapTask.builder()
            .id(TASK_ID)
            .activityId(ACTIVITY_ID)
            .name("商品を探す")
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    StoryMapStory placement =
        StoryMapStory.builder()
            .id(PLACEMENT_ID)
            .taskId(TASK_ID)
            .backlogItemId(ITEM_ID)
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .build();
    BacklogItem item =
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("検索フォームを表示する")
            .status(BacklogItemStatus.ESTIMATED)
            .storyPoint(3)
            .scrumTeamId(TEAM_ID)
            .creatorEmployeeId(PO_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
        .thenReturn(List.of(activity));
    when(storyMapTaskRepository.findByActivityIdIn(List.of(ACTIVITY_ID))).thenReturn(List.of(task));
    when(storyMapStoryRepository.findByTaskIdIn(List.of(TASK_ID))).thenReturn(List.of(placement));
    when(backlogItemRepository.findAllById(List.of(ITEM_ID))).thenReturn(List.of(item));

    StoryMapTreeData tree = service.getTree(MAP_ID, STAKEHOLDER_ID);

    assertThat(tree.storyMap()).isEqualTo(map);
    assertThat(tree.activities()).hasSize(1);
    StoryMapTreeData.ActivityNode activityNode = tree.activities().get(0);
    assertThat(activityNode.activity()).isEqualTo(activity);
    assertThat(activityNode.tasks()).hasSize(1);
    StoryMapTreeData.TaskNode taskNode = activityNode.tasks().get(0);
    assertThat(taskNode.task()).isEqualTo(task);
    assertThat(taskNode.stories()).hasSize(1);
    StoryMapTreeData.StoryNode storyNode = taskNode.stories().get(0);
    assertThat(storyNode.placement()).isEqualTo(placement);
    assertThat(storyNode.backlogItem().getTitle()).isEqualTo("検索フォームを表示する");
    assertThat(storyNode.backlogItem().getStoryPoint()).isEqualTo(3);
    assertThat(storyNode.backlogItem().getStatus()).isEqualTo(BacklogItemStatus.ESTIMATED);
  }

  @Test
  @DisplayName("ツリーを取得したとき、Release Sliceと割り当てStoryが解決されていること")
  void shouldGetTreeWithReleaseSlices() {
    StoryMapReleaseSlice slice =
        StoryMapReleaseSlice.builder()
            .id(SLICE_ID)
            .storyMapId(MAP_ID)
            .name("MVP")
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    ReleaseSliceStory assignment =
        ReleaseSliceStory.builder()
            .id(ASSIGNMENT_ID)
            .releaseSliceId(SLICE_ID)
            .backlogItemId(ITEM_ID)
            .createdAt(LocalDateTime.now())
            .build();
    BacklogItem item =
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("検索フォームを表示する")
            .status(BacklogItemStatus.ESTIMATED)
            .storyPoint(5)
            .scrumTeamId(TEAM_ID)
            .creatorEmployeeId(PO_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
        .thenReturn(List.of());
    when(releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
        .thenReturn(List.of(slice));
    when(releaseSliceStoryRepository.findByReleaseSliceIdIn(List.of(SLICE_ID)))
        .thenReturn(List.of(assignment));
    when(backlogItemRepository.findAllById(List.of(ITEM_ID))).thenReturn(List.of(item));

    StoryMapTreeData tree = service.getTree(MAP_ID, STAKEHOLDER_ID);

    assertThat(tree.releaseSlices()).hasSize(1);
    StoryMapTreeData.SliceNode sliceNode = tree.releaseSlices().get(0);
    assertThat(sliceNode.slice()).isEqualTo(slice);
    assertThat(sliceNode.stories()).hasSize(1);
    assertThat(sliceNode.stories().get(0).assignment()).isEqualTo(assignment);
    assertThat(sliceNode.stories().get(0).backlogItem().getStoryPoint()).isEqualTo(5);
  }

  @Test
  @DisplayName("ステークホルダーがツリーを取得したとき、参照できること")
  void shouldAllowStakeholderToView() {
    when(storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
        .thenReturn(List.of());

    StoryMapTreeData tree = service.getTree(MAP_ID, STAKEHOLDER_ID);

    assertThat(tree.storyMap()).isEqualTo(map);
    assertThat(tree.activities()).isEmpty();
  }

  @Test
  @DisplayName("チーム外の者がツリーを取得したとき、権限エラーとなること")
  void shouldDenyOutsider() {
    doThrow(new BacklogItemPermissionDeniedException("denied"))
        .when(support)
        .requireViewer(any(StoryMap.class), any(SnowflakeId.class));

    assertThatThrownBy(() -> service.getTree(MAP_ID, OUTSIDER_ID))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }

  @Test
  @DisplayName("変更履歴を変更日時の新しい順に取得できる")
  void getChangeHistories() {
    StoryMapChangeHistory history =
        StoryMapChangeHistory.builder()
            .id(SnowflakeId.of(9_001L))
            .storyMapId(MAP_ID)
            .changeType(StoryMapChangeType.CREATE)
            .targetEntity("ACTIVITY")
            .targetId(SnowflakeId.of(9_002L))
            .changeContent("Activity「探す」を作成")
            .changedById(PO_ID)
            .changedAt(LocalDateTime.of(2026, 12, 4, 10, 0))
            .build();
    when(changeHistoryRepository.findByStoryMapIdOrderByChangedAtDescIdDesc(MAP_ID))
        .thenReturn(List.of(history));

    List<StoryMapChangeHistory> result = service.getChangeHistories(MAP_ID, PO_ID);

    assertThat(result).containsExactly(history);
  }
}
