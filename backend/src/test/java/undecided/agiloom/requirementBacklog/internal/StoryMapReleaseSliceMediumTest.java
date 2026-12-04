package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Story Map Release SliceのDB連携（UC-BL-023 第2段）")
class StoryMapReleaseSliceMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(1126010L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1126500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1126011L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1126012L);
  private static final SnowflakeId ITEM_ID_1 = SnowflakeId.of(1126400L);
  private static final SnowflakeId ITEM_ID_2 = SnowflakeId.of(1126401L);
  private static final SnowflakeId UNPLACED_ITEM_ID = SnowflakeId.of(1126402L);

  @Autowired private StoryMapCommandService mapCommandService;
  @Autowired private StoryMapActivityCommandService activityCommandService;
  @Autowired private StoryMapTaskCommandService taskCommandService;
  @Autowired private StoryMapStoryCommandService storyCommandService;
  @Autowired private StoryMapReleaseSliceCommandService sliceCommandService;
  @Autowired private ReleaseSliceStoryCommandService assignmentCommandService;
  @Autowired private StoryMapQueryService queryService;
  @Autowired private StoryMapResponseConverter converter;
  @Autowired private StoryMapReleaseSliceRepository releaseSliceRepository;
  @Autowired private ReleaseSliceStoryRepository releaseSliceStoryRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private EntityManager entityManager;

  private SnowflakeId mapId;
  private SnowflakeId taskId;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Release Sliceテストチーム")
            .poEmployeeId(PO_ID)
            .memberEmployeeIds(List.of(PO_ID, MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    saveItem(ITEM_ID_1, "検索フォームを表示する", 3);
    saveItem(ITEM_ID_2, "カートに入れる", 5);
    saveItem(UNPLACED_ITEM_ID, "未配置のストーリー", 2);
    mapId =
        mapCommandService.execute(
            CreateStoryMapCommand.builder()
                .scrumTeamId(TEAM_ID)
                .productId(PRODUCT_ID)
                .mapName("購入体験マップ")
                .actorEmployeeId(PO_ID)
                .build());
    SnowflakeId activityId =
        activityCommandService.execute(
            AddStoryMapActivityCommand.builder()
                .storyMapId(mapId)
                .name("探す")
                .actorEmployeeId(MEMBER_ID)
                .build());
    taskId =
        taskCommandService.execute(
            AddStoryMapTaskCommand.builder()
                .activityId(activityId)
                .name("商品を探す")
                .actorEmployeeId(MEMBER_ID)
                .build());
    storyCommandService.execute(
        PlaceStoryMapStoryCommand.builder()
            .taskId(taskId)
            .backlogItemId(ITEM_ID_1)
            .actorEmployeeId(MEMBER_ID)
            .build());
    storyCommandService.execute(
        PlaceStoryMapStoryCommand.builder()
            .taskId(taskId)
            .backlogItemId(ITEM_ID_2)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
  }

  private void saveItem(SnowflakeId id, String title, int storyPoint) {
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(id)
            .title(title)
            .storyPoint(storyPoint)
            .scrumTeamId(TEAM_ID)
            .creatorEmployeeId(PO_ID)
            .creatorName("テストPO")
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
  }

  private SnowflakeId addSlice(String name) {
    return sliceCommandService.execute(
        AddStoryMapReleaseSliceCommand.builder()
            .storyMapId(mapId)
            .name(name)
            .actorEmployeeId(MEMBER_ID)
            .build());
  }

  @Test
  @DisplayName("Sliceを作成しStoryを割り当てたとき、ツリーに件数とポイント合計が返ること")
  void shouldAssignStoriesAndAggregate() {
    SnowflakeId sliceId1 = addSlice("MVP");
    SnowflakeId sliceId2 = addSlice("第2リリース");
    assignmentCommandService.execute(
        AssignReleaseSliceStoryCommand.builder()
            .sliceId(sliceId1)
            .backlogItemId(ITEM_ID_1)
            .actorEmployeeId(MEMBER_ID)
            .build());
    assignmentCommandService.execute(
        AssignReleaseSliceStoryCommand.builder()
            .sliceId(sliceId1)
            .backlogItemId(ITEM_ID_2)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    StoryMapTreeResponse tree = converter.toTreeResponse(queryService.getTree(mapId, MEMBER_ID));
    assertThat(tree.getReleaseSlices()).hasSize(2);
    StoryMapTreeResponse.ReleaseSliceNode first = tree.getReleaseSlices().get(0);
    assertThat(first.getName()).isEqualTo("MVP");
    assertThat(first.getStoryCount()).isEqualTo(2);
    assertThat(first.getTotalStoryPoints()).isEqualTo(8);
    assertThat(first.getStories()).extracting(StoryMapTreeResponse.AssignedStoryNode::getTitle)
        .containsExactly("検索フォームを表示する", "カートに入れる");

    // 別のSliceへの割り当ては付け替えになる
    assignmentCommandService.execute(
        AssignReleaseSliceStoryCommand.builder()
            .sliceId(sliceId2)
            .backlogItemId(ITEM_ID_2)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    StoryMapTreeResponse moved = converter.toTreeResponse(queryService.getTree(mapId, MEMBER_ID));
    assertThat(moved.getReleaseSlices().get(0).getStoryCount()).isEqualTo(1);
    assertThat(moved.getReleaseSlices().get(0).getTotalStoryPoints()).isEqualTo(3);
    assertThat(moved.getReleaseSlices().get(1).getStoryCount()).isEqualTo(1);
    assertThat(moved.getReleaseSlices().get(1).getTotalStoryPoints()).isEqualTo(5);
  }

  @Test
  @DisplayName("配置されていないStoryを割り当てたとき、エラーとなること")
  void shouldFailWhenAssigningUnplacedStory() {
    SnowflakeId sliceId = addSlice("MVP");

    assertThatThrownBy(
            () ->
                assignmentCommandService.execute(
                    AssignReleaseSliceStoryCommand.builder()
                        .sliceId(sliceId)
                        .backlogItemId(UNPLACED_ITEM_ID)
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("Sliceを削除したとき割り当てごと消え、マップを削除したときSliceごと消えること")
  void shouldDeleteSliceAndMapCascades() {
    SnowflakeId sliceId = addSlice("MVP");
    assignmentCommandService.execute(
        AssignReleaseSliceStoryCommand.builder()
            .sliceId(sliceId)
            .backlogItemId(ITEM_ID_1)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();

    sliceCommandService.execute(
        DeleteStoryMapReleaseSliceCommand.builder()
            .sliceId(sliceId)
            .actorEmployeeId(PO_ID)
            .build());
    entityManager.flush();
    entityManager.clear();
    assertThat(releaseSliceRepository.findById(sliceId)).isEmpty();
    assertThat(releaseSliceStoryRepository.findByReleaseSliceIdIn(List.of(sliceId))).isEmpty();

    SnowflakeId sliceId2 = addSlice("第2リリース");
    mapCommandService.execute(
        DeleteStoryMapCommand.builder().storyMapId(mapId).actorEmployeeId(PO_ID).build());
    entityManager.flush();
    entityManager.clear();
    assertThat(releaseSliceRepository.findById(sliceId2)).isEmpty();
  }
}
