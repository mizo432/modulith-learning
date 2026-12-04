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
import undecided.agiloom.requirementBacklog.spi.BacklogItemPermissionDeniedException;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeHistory;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Story Map変更履歴のDB連携（UC-BL-023 第3段）")
class StoryMapChangeHistoryMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(1129010L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1129500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1129011L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1129012L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1129999L);

  @Autowired private StoryMapCommandService mapCommandService;
  @Autowired private StoryMapActivityCommandService activityCommandService;
  @Autowired private StoryMapReleaseSliceCommandService sliceCommandService;
  @Autowired private StoryMapQueryService queryService;
  @Autowired private StoryMapChangeHistoryRepository changeHistoryRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("変更履歴テストチーム")
            .poEmployeeId(PO_ID)
            .memberEmployeeIds(List.of(PO_ID, MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    entityManager.flush();
  }

  private SnowflakeId createMap() {
    return mapCommandService.execute(
        CreateStoryMapCommand.builder()
            .scrumTeamId(TEAM_ID)
            .productId(PRODUCT_ID)
            .mapName("購入体験マップ")
            .actorEmployeeId(PO_ID)
            .build());
  }

  @Test
  @DisplayName("変更が記録され、新しい順に取得できる")
  void historiesAreRecordedNewestFirst() {
    SnowflakeId mapId = createMap();
    SnowflakeId activityId =
        activityCommandService.execute(
            AddStoryMapActivityCommand.builder()
                .storyMapId(mapId)
                .name("探す")
                .actorEmployeeId(MEMBER_ID)
                .build());
    activityCommandService.execute(
        UpdateStoryMapActivityCommand.builder()
            .activityId(activityId)
            .name("探して比べる")
            .actorEmployeeId(MEMBER_ID)
            .build());
    sliceCommandService.execute(
        AddStoryMapReleaseSliceCommand.builder()
            .storyMapId(mapId)
            .name("MVP")
            .actorEmployeeId(PO_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    List<StoryMapChangeHistory> histories = queryService.getChangeHistories(mapId, PO_ID);

    assertThat(histories).hasSize(4);
    assertThat(histories.get(0).getChangeType()).isEqualTo(StoryMapChangeType.CREATE);
    assertThat(histories.get(0).getTargetEntity()).isEqualTo("RELEASE_SLICE");
    assertThat(histories.get(0).getChangeContent()).contains("MVP");
    assertThat(histories.get(1).getChangeType()).isEqualTo(StoryMapChangeType.UPDATE);
    assertThat(histories.get(1).getTargetEntity()).isEqualTo("ACTIVITY");
    assertThat(histories.get(1).getChangedById()).isEqualTo(MEMBER_ID);
    assertThat(histories.get(2).getChangeType()).isEqualTo(StoryMapChangeType.CREATE);
    assertThat(histories.get(2).getTargetEntity()).isEqualTo("ACTIVITY");
    assertThat(histories.get(3).getChangeType()).isEqualTo(StoryMapChangeType.CREATE);
    assertThat(histories.get(3).getTargetEntity()).isEqualTo("STORY_MAP");
  }

  @Test
  @DisplayName("マップを削除すると変更履歴も削除される")
  void historiesAreDeletedWithMap() {
    SnowflakeId mapId = createMap();
    activityCommandService.execute(
        AddStoryMapActivityCommand.builder()
            .storyMapId(mapId)
            .name("探す")
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    assertThat(changeHistoryRepository.findByStoryMapIdOrderByChangedAtDescIdDesc(mapId))
        .hasSize(2);

    mapCommandService.execute(
        DeleteStoryMapCommand.builder().storyMapId(mapId).actorEmployeeId(PO_ID).build());
    entityManager.flush();

    assertThat(changeHistoryRepository.findByStoryMapIdOrderByChangedAtDescIdDesc(mapId))
        .isEmpty();
  }

  @Test
  @DisplayName("参照権限のないユーザーは変更履歴を取得できない")
  void outsiderCannotReadHistories() {
    SnowflakeId mapId = createMap();
    entityManager.flush();

    assertThatThrownBy(() -> queryService.getChangeHistories(mapId, OUTSIDER_ID))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }
}
