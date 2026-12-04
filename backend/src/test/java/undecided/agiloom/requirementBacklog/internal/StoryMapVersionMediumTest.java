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
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeHistory;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.agiloom.requirementBacklog.spi.StoryMapPersona;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Story Mapの公開とバージョン管理のDB連携（UC-BL-023 第4段）")
class StoryMapVersionMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(1127010L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1127500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1127011L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1127012L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(1127600L);
  private static final SnowflakeId PERSONA_ID = SnowflakeId.of(1127700L);

  @Autowired private StoryMapCommandService mapCommandService;
  @Autowired private StoryMapActivityCommandService activityCommandService;
  @Autowired private StoryMapTaskCommandService taskCommandService;
  @Autowired private StoryMapStoryCommandService storyCommandService;
  @Autowired private StoryMapReleaseSliceCommandService sliceCommandService;
  @Autowired private ReleaseSliceStoryCommandService assignmentCommandService;
  @Autowired private StoryMapQueryService queryService;
  @Autowired private StoryMapRepository storyMapRepository;
  @Autowired private StoryMapActivityRepository activityRepository;
  @Autowired private StoryMapTaskRepository taskRepository;
  @Autowired private StoryMapStoryRepository storyRepository;
  @Autowired private StoryMapPersonaRepository personaRepository;
  @Autowired private StoryMapReleaseSliceRepository sliceRepository;
  @Autowired private ReleaseSliceStoryRepository assignmentRepository;
  @Autowired private StoryMapChangeHistoryRepository changeHistoryRepository;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  private SnowflakeId mapId;
  private SnowflakeId sliceId;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("バージョン管理テストチーム")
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
    sliceId =
        sliceCommandService.execute(
            AddStoryMapReleaseSliceCommand.builder()
                .storyMapId(mapId)
                .name("MVP")
                .actorEmployeeId(MEMBER_ID)
                .build());
    assignmentCommandService.execute(
        AssignReleaseSliceStoryCommand.builder()
            .sliceId(sliceId)
            .backlogItemId(ITEM_ID)
            .actorEmployeeId(MEMBER_ID)
            .build());
    personaRepository.save(
        StoryMapPersona.builder()
            .id(SnowflakeId.of(1127800L))
            .storyMapId(mapId)
            .personaId(PERSONA_ID)
            .createdAt(LocalDateTime.now())
            .build());
    entityManager.flush();
  }

  private void publish() {
    mapCommandService.execute(
        PublishStoryMapCommand.builder().storyMapId(mapId).actorEmployeeId(PO_ID).build());
    entityManager.flush();
    entityManager.clear();
  }

  @Test
  @DisplayName("公開は PO のみ可能で、初回公開でバージョン番号「1」が付く")
  void publishIsPoOnlyAndAssignsVersionOne() {
    assertThatThrownBy(
            () ->
                mapCommandService.execute(
                    PublishStoryMapCommand.builder()
                        .storyMapId(mapId)
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);

    publish();

    StoryMap published = storyMapRepository.findById(mapId).orElseThrow();
    assertThat(published.getStatus()).isEqualTo(StoryMapStatus.PUBLISHED);
    assertThat(published.getMapVersion()).isEqualTo("1");
    assertThat(published.getSeriesId()).isEqualTo(mapId);
    List<StoryMapChangeHistory> histories =
        changeHistoryRepository.findByStoryMapIdOrderByChangedAtDescIdDesc(mapId);
    assertThat(histories.get(0).getChangeType()).isEqualTo(StoryMapChangeType.UPDATE);
    assertThat(histories.get(0).getChangeContent()).contains("公開");
  }

  @Test
  @DisplayName("公開済みマップは編集・削除できない")
  void publishedMapCannotBeEdited() {
    publish();
    assertThatThrownBy(
            () ->
                activityCommandService.execute(
                    AddStoryMapActivityCommand.builder()
                        .storyMapId(mapId)
                        .name("買う")
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () ->
                mapCommandService.execute(
                    DeleteStoryMapCommand.builder()
                        .storyMapId(mapId)
                        .actorEmployeeId(PO_ID)
                        .build()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("新しいバージョンはマップ一式を複製し、複製元は変わらない")
  void createVersionCopiesEverything() {
    publish();
    SnowflakeId newMapId =
        mapCommandService.execute(
            CreateStoryMapVersionCommand.builder()
                .storyMapId(mapId)
                .actorEmployeeId(MEMBER_ID)
                .build());
    entityManager.flush();
    entityManager.clear();

    StoryMap copy = storyMapRepository.findById(newMapId).orElseThrow();
    assertThat(copy.getStatus()).isEqualTo(StoryMapStatus.DRAFT);
    assertThat(copy.getMapVersion()).isEqualTo("2");
    assertThat(copy.getSeriesId()).isEqualTo(mapId);
    assertThat(copy.getMapName()).isEqualTo("購入体験マップ");

    List<StoryMapActivity> activities =
        activityRepository.findByStoryMapIdOrderByDisplayOrderAsc(newMapId);
    assertThat(activities).hasSize(1);
    assertThat(activities.get(0).getName()).isEqualTo("探す");
    List<StoryMapTask> tasks =
        taskRepository.findByActivityIdOrderByDisplayOrderAsc(activities.get(0).getId());
    assertThat(tasks).hasSize(1);
    assertThat(tasks.get(0).getName()).isEqualTo("商品を探す");
    assertThat(storyRepository.findByTaskIdOrderByDisplayOrderAsc(tasks.get(0).getId()))
        .extracting(s -> s.getBacklogItemId())
        .containsExactly(ITEM_ID);
    assertThat(personaRepository.findByStoryMapIdOrderByCreatedAtAsc(newMapId))
        .extracting(StoryMapPersona::getPersonaId)
        .containsExactly(PERSONA_ID);
    var slices = sliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(newMapId);
    assertThat(slices).hasSize(1);
    assertThat(slices.get(0).getName()).isEqualTo("MVP");
    assertThat(
            assignmentRepository.findByReleaseSliceIdOrderByCreatedAtAsc(slices.get(0).getId()))
        .extracting(a -> a.getBacklogItemId())
        .containsExactly(ITEM_ID);

    // 複製元は公開済みのまま変わらない
    StoryMap source = storyMapRepository.findById(mapId).orElseThrow();
    assertThat(source.getStatus()).isEqualTo(StoryMapStatus.PUBLISHED);
    assertThat(source.getMapVersion()).isEqualTo("1");
    assertThat(activityRepository.findByStoryMapIdOrderByDisplayOrderAsc(mapId)).hasSize(1);

    // バージョン履歴が双方に記録され、複製先の履歴はそれだけである
    List<StoryMapChangeHistory> sourceHistories =
        changeHistoryRepository.findByStoryMapIdOrderByChangedAtDescIdDesc(mapId);
    assertThat(sourceHistories.get(0).getChangeType()).isEqualTo(StoryMapChangeType.VERSION);
    assertThat(sourceHistories.get(0).getChangeContent()).contains("バージョン2を作成");
    List<StoryMapChangeHistory> copyHistories =
        changeHistoryRepository.findByStoryMapIdOrderByChangedAtDescIdDesc(newMapId);
    assertThat(copyHistories).hasSize(1);
    assertThat(copyHistories.get(0).getChangeType()).isEqualTo(StoryMapChangeType.VERSION);

    // バージョン一覧は古い順に返り、複製先は編集できる
    assertThat(queryService.getVersions(newMapId, PO_ID))
        .extracting(StoryMap::getMapVersion)
        .containsExactly("1", "2");
    activityCommandService.execute(
        AddStoryMapActivityCommand.builder()
            .storyMapId(newMapId)
            .name("買う")
            .actorEmployeeId(MEMBER_ID)
            .build());
  }

  @Test
  @DisplayName("複製先を公開してもバージョン番号は維持され、さらに次のバージョンを作成できる")
  void secondGenerationVersion() {
    publish();
    SnowflakeId newMapId =
        mapCommandService.execute(
            CreateStoryMapVersionCommand.builder()
                .storyMapId(mapId)
                .actorEmployeeId(MEMBER_ID)
                .build());
    mapCommandService.execute(
        PublishStoryMapCommand.builder().storyMapId(newMapId).actorEmployeeId(PO_ID).build());
    entityManager.flush();
    entityManager.clear();
    assertThat(storyMapRepository.findById(newMapId).orElseThrow().getMapVersion())
        .isEqualTo("2");

    SnowflakeId thirdMapId =
        mapCommandService.execute(
            CreateStoryMapVersionCommand.builder()
                .storyMapId(newMapId)
                .actorEmployeeId(PO_ID)
                .build());
    entityManager.flush();
    entityManager.clear();
    assertThat(storyMapRepository.findById(thirdMapId).orElseThrow().getMapVersion())
        .isEqualTo("3");
    assertThat(queryService.getVersions(thirdMapId, PO_ID))
        .extracting(StoryMap::getMapVersion)
        .containsExactly("1", "2", "3");
  }
}
