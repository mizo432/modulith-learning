package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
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
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("Story Mapの公開とバージョン管理の単体テスト（UC-BL-023 第4段）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoryMapVersioningTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 20, 0);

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
  @Mock private StoryMapHistoryRecorder historyRecorder;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private StoryMapCommandService commandService;
  private StoryMapQueryService queryService;

  @BeforeEach
  void setUp() {
    commandService =
        new StoryMapCommandService(
            storyMapRepository,
            storyMapActivityRepository,
            storyMapTaskRepository,
            storyMapStoryRepository,
            storyMapPersonaRepository,
            releaseSliceRepository,
            releaseSliceStoryRepository,
            support,
            historyRecorder,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    queryService =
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
  }

  private StoryMap mapOf(StoryMapStatus status, String mapVersion) {
    return StoryMap.builder()
        .id(MAP_ID)
        .scrumTeamId(TEAM_ID)
        .productId(PRODUCT_ID)
        .seriesId(MAP_ID)
        .mapName("購入体験マップ")
        .creatorEmployeeId(PO_ID)
        .status(status)
        .mapVersion(mapVersion)
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  @Test
  @DisplayName("公開するとバージョン番号が未設定なら「1」が設定される")
  void publishAssignsFirstVersion() {
    StoryMap map = mapOf(StoryMapStatus.DRAFT, null);
    map.publish(PO_ID, NOW);
    assertThat(map.getStatus()).isEqualTo(StoryMapStatus.PUBLISHED);
    assertThat(map.getMapVersion()).isEqualTo("1");
  }

  @Test
  @DisplayName("公開しても既存のバージョン番号は維持される")
  void publishKeepsExistingVersion() {
    StoryMap map = mapOf(StoryMapStatus.DRAFT, "3");
    map.publish(PO_ID, NOW);
    assertThat(map.getMapVersion()).isEqualTo("3");
  }

  @Test
  @DisplayName("一般更新で PUBLISHED へ遷移させることはできない")
  void updateCannotPublish() {
    when(support.requireMap(MAP_ID)).thenReturn(mapOf(StoryMapStatus.DRAFT, null));
    assertThatThrownBy(
            () ->
                commandService.execute(
                    UpdateStoryMapCommand.builder()
                        .storyMapId(MAP_ID)
                        .mapName("購入体験マップ")
                        .status(StoryMapStatus.PUBLISHED)
                        .actorEmployeeId(PO_ID)
                        .build()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("公開済みマップは再度公開できない")
  void cannotPublishTwice() {
    when(support.requireMap(MAP_ID)).thenReturn(mapOf(StoryMapStatus.PUBLISHED, "1"));
    assertThatThrownBy(
            () ->
                commandService.execute(
                    PublishStoryMapCommand.builder()
                        .storyMapId(MAP_ID)
                        .actorEmployeeId(PO_ID)
                        .build()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("公開されていないマップからは新しいバージョンを作成できない")
  void createVersionRequiresPublished() {
    when(support.requireMap(MAP_ID)).thenReturn(mapOf(StoryMapStatus.DRAFT, null));
    assertThatThrownBy(
            () ->
                commandService.execute(
                    CreateStoryMapVersionCommand.builder()
                        .storyMapId(MAP_ID)
                        .actorEmployeeId(PO_ID)
                        .build()))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("バージョン一覧はバージョン番号の数値昇順で返る")
  void versionsAreSortedNumerically() {
    StoryMap base = mapOf(StoryMapStatus.PUBLISHED, "1");
    when(support.requireMap(MAP_ID)).thenReturn(base);
    when(storyMapRepository.findBySeriesIdOrderByCreatedAtAsc(MAP_ID))
        .thenReturn(
            List.of(
                mapOf(StoryMapStatus.DRAFT, "10"),
                mapOf(StoryMapStatus.PUBLISHED, "2"),
                mapOf(StoryMapStatus.PUBLISHED, "1")));
    List<StoryMap> versions = queryService.getVersions(MAP_ID, PO_ID);
    assertThat(versions).extracting(StoryMap::getMapVersion).containsExactly("1", "2", "10");
  }
}
