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
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Story MapのDB連携（UC-BL-023 第1段）")
class StoryMapMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(827010L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(827500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(827011L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(827012L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(827400L);

  @Autowired private StoryMapCommandService mapCommandService;
  @Autowired private StoryMapActivityCommandService activityCommandService;
  @Autowired private StoryMapTaskCommandService taskCommandService;
  @Autowired private StoryMapStoryCommandService storyCommandService;
  @Autowired private StoryMapQueryService queryService;
  @Autowired private StoryMapRepository storyMapRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Story Mapテストチーム")
            .poEmployeeId(PO_ID)
            .memberEmployeeIds(List.of(PO_ID, MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("検索フォームを表示する")
            .storyPoint(3)
            .scrumTeamId(TEAM_ID)
            .creatorEmployeeId(PO_ID)
            .creatorName("テストPO")
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
  }

  @Test
  @DisplayName("マップを作成しActivity・Task・配置を追加したとき、再取得してツリーが永続化されていること")
  void shouldPersistTree() {
    SnowflakeId mapId =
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
    SnowflakeId taskId =
        taskCommandService.execute(
            AddStoryMapTaskCommand.builder()
                .activityId(activityId)
                .name("商品を探す")
                .actorEmployeeId(MEMBER_ID)
                .build());
    storyCommandService.execute(
        PlaceStoryMapStoryCommand.builder()
            .taskId(taskId)
            .backlogItemId(ITEM_ID)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    StoryMapTreeData tree = queryService.getTree(mapId, MEMBER_ID);
    assertThat(tree.storyMap().getMapName()).isEqualTo("購入体験マップ");
    assertThat(tree.storyMap().getStatus()).isEqualTo(StoryMapStatus.DRAFT);
    assertThat(tree.storyMap().getProductId()).isEqualTo(PRODUCT_ID);
    assertThat(tree.activities()).hasSize(1);
    assertThat(tree.activities().get(0).activity().getName()).isEqualTo("探す");
    assertThat(tree.activities().get(0).tasks()).hasSize(1);
    assertThat(tree.activities().get(0).tasks().get(0).task().getName()).isEqualTo("商品を探す");
    assertThat(tree.activities().get(0).tasks().get(0).stories()).hasSize(1);
    assertThat(tree.activities().get(0).tasks().get(0).stories().get(0).backlogItem().getTitle())
        .isEqualTo("検索フォームを表示する");

    assertThat(queryService.findMaps(TEAM_ID, PO_ID)).hasSize(1);
  }

  @Test
  @DisplayName("マップを削除したとき、配下も含めて削除されていること")
  void shouldDeleteMapWithChildren() {
    SnowflakeId mapId =
        mapCommandService.execute(
            CreateStoryMapCommand.builder()
                .scrumTeamId(TEAM_ID)
                .productId(PRODUCT_ID)
                .mapName("削除対象マップ")
                .actorEmployeeId(PO_ID)
                .build());
    SnowflakeId activityId =
        activityCommandService.execute(
            AddStoryMapActivityCommand.builder()
                .storyMapId(mapId)
                .name("探す")
                .actorEmployeeId(PO_ID)
                .build());
    taskCommandService.execute(
        AddStoryMapTaskCommand.builder()
            .activityId(activityId)
            .name("商品を探す")
            .actorEmployeeId(PO_ID)
            .build());
    entityManager.flush();

    mapCommandService.execute(
        DeleteStoryMapCommand.builder().storyMapId(mapId).actorEmployeeId(PO_ID).build());
    entityManager.flush();
    entityManager.clear();

    assertThat(storyMapRepository.findById(mapId)).isEmpty();
    assertThatThrownBy(() -> queryService.getTree(mapId, PO_ID))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
