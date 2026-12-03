package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardData;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardEntry;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardFilter;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.Feature;
import undecided.agiloom.requirementBacklog.spi.FeatureBacklogItem;
import undecided.agiloom.requirementBacklog.spi.FeatureStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("FeatureダッシュボードのDB連携（UC-BL-026）")
class FeatureDashboardMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(829010L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(829011L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(829099L);
  private static final SnowflakeId FEATURE_ID = SnowflakeId.of(829020L);
  private static final SnowflakeId ITEM_DONE = SnowflakeId.of(829030L);
  private static final SnowflakeId ITEM_IN_PROGRESS = SnowflakeId.of(829031L);
  private static final SnowflakeId ITEM_TARGET = SnowflakeId.of(829040L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 22, 30);

  @Autowired private FeatureDashboardQueryService dashboardService;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private FeatureRepository featureRepository;
  @Autowired private FeatureBacklogItemRepository featureBacklogItemRepository;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private BacklogItemRelationRepository backlogItemRelationRepository;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("ダッシュボードテストチーム")
            .poEmployeeId(PO_ID)
            .memberEmployeeIds(List.of())
            .stakeholderEmployeeIds(List.of())
            .updatedAt(NOW)
            .build());
    featureRepository.save(
        Feature.builder()
            .id(FEATURE_ID)
            .name("ダッシュボード対象Feature")
            .status(FeatureStatus.IN_PROGRESS)
            .scrumTeamId(TEAM_ID)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build());
    backlogItemRepository.save(item(ITEM_DONE, BacklogItemStatus.DONE));
    backlogItemRepository.save(item(ITEM_IN_PROGRESS, BacklogItemStatus.IN_PROGRESS));
    backlogItemRepository.save(item(ITEM_TARGET, BacklogItemStatus.ACCEPTED));
    featureBacklogItemRepository.save(association(ITEM_DONE));
    featureBacklogItemRepository.save(association(ITEM_IN_PROGRESS));
    backlogItemRelationRepository.save(
        BacklogItemRelation.builder()
            .id(SnowflakeId.of(829050L))
            .sourceItemId(ITEM_DONE)
            .targetItemId(ITEM_TARGET)
            .relationType(BacklogItemRelationType.DEPENDENCY)
            .createdBy(PO_ID)
            .createdAt(NOW)
            .build());
  }

  private BacklogItem item(SnowflakeId id, BacklogItemStatus status) {
    return BacklogItem.builder()
        .id(id)
        .title("項目 " + id.value())
        .creatorName("作成者")
        .scrumTeamId(TEAM_ID)
        .status(status)
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  private FeatureBacklogItem association(SnowflakeId backlogItemId) {
    return FeatureBacklogItem.builder()
        .featureId(FEATURE_ID)
        .backlogItemId(backlogItemId)
        .createdAt(NOW)
        .build();
  }

  @Test
  @DisplayName("永続化したFeature・バックログ項目・関連付けから、ダッシュボードの集計が取得できる")
  void aggregatesPersistedData() {
    FeatureDashboardData result = dashboardService.getDashboard(TEAM_ID, PO_ID);

    assertThat(result.totalFeatureCount()).isEqualTo(1);
    assertThat(result.inProgressFeatureCount()).isEqualTo(1);
    FeatureDashboardEntry entry = result.features().get(0);
    assertThat(entry.featureName()).isEqualTo("ダッシュボード対象Feature");
    assertThat(entry.storyTotalCount()).isEqualTo(2);
    assertThat(entry.storyCompletedCount()).isEqualTo(1);
    assertThat(entry.storyInProgressCount()).isEqualTo(1);
    assertThat(entry.storyPendingCount()).isEqualTo(0);
    assertThat(entry.valueRealizationStatus()).isEqualTo("実現中");
    assertThat(entry.dependencyCount()).isEqualTo(1);
    assertThat(entry.unresolvedDependencyCount()).isEqualTo(1);
    assertThat(entry.releaseReadinessStatus()).isEqualTo("準備中");
  }

  @Test
  @DisplayName("権限のない従業員が取得したとき、権限例外が発生する")
  void outsiderIsDenied() {
    assertThatThrownBy(() -> dashboardService.getDashboard(TEAM_ID, OUTSIDER_ID))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }

  @Test
  @DisplayName("状態フィルタを指定したとき、DB上の一致するFeatureだけが返る")
  void filtersByStatus() {
    FeatureDashboardData done =
        dashboardService.getDashboard(
            TEAM_ID, PO_ID, new FeatureDashboardFilter(FeatureStatus.DONE, null, null));
    assertThat(done.totalFeatureCount()).isEqualTo(0);
    assertThat(done.features()).isEmpty();

    FeatureDashboardData inProgress =
        dashboardService.getDashboard(
            TEAM_ID, PO_ID, new FeatureDashboardFilter(FeatureStatus.IN_PROGRESS, null, null));
    assertThat(inProgress.totalFeatureCount()).isEqualTo(1);
    assertThat(inProgress.features().get(0).featureId()).isEqualTo(FEATURE_ID);
  }

  @Test
  @DisplayName("永続化したFeatureとStoryから進捗レポートを生成したとき、集計値がCSVに含まれる")
  void generatesProgressReportFromPersistedData() {
    String report = dashboardService.generateProgressReport(FEATURE_ID, PO_ID);

    assertThat(report).contains("Feature名,ダッシュボード対象Feature");
    assertThat(report).contains("状態,進行中");
    assertThat(report).contains("開発進捗（Story総数）,2");
    assertThat(report).contains("開発進捗（完了）,1");
    assertThat(report).contains("開発進捗（進行中）,1");
    assertThat(report).contains("価値の実現状況,実現中");
    assertThat(report).contains("提供準備状況,準備中");
    assertThat(report).contains("依存関係（総数）,1");
    assertThat(report).contains("依存関係（未解決）,1");
    assertThat(report).contains("リリース見通し,開発完了後に提供可能");
  }
}
