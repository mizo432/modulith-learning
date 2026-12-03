package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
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

@Tag("small")
@DisplayName("FeatureDashboardQueryServiceのテスト")
class FeatureDashboardQueryServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PO = SnowflakeId.of(1001L);
  private static final SnowflakeId MEMBER = SnowflakeId.of(1002L);
  private static final SnowflakeId STAKEHOLDER = SnowflakeId.of(1003L);
  private static final SnowflakeId OUTSIDER = SnowflakeId.of(1999L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 22, 0);

  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository =
      mock(ScrumTeamSubsetRepository.class);
  private final FeatureRepository featureRepository = mock(FeatureRepository.class);
  private final FeatureBacklogItemRepository featureBacklogItemRepository =
      mock(FeatureBacklogItemRepository.class);
  private final BacklogItemRepository backlogItemRepository = mock(BacklogItemRepository.class);
  private final BacklogItemRelationRepository backlogItemRelationRepository =
      mock(BacklogItemRelationRepository.class);
  private final FeatureDashboardQueryService service =
      new FeatureDashboardQueryService(
          scrumTeamSubsetRepository,
          featureRepository,
          featureBacklogItemRepository,
          backlogItemRepository,
          backlogItemRelationRepository,
          Clock.fixed(
              NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()));

  private void stubTeam() {
    ScrumTeamSubset subset =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Team")
            .poEmployeeId(PO)
            .smEmployeeId(SnowflakeId.of(1004L))
            .memberEmployeeIds(List.of(MEMBER))
            .stakeholderEmployeeIds(List.of(STAKEHOLDER))
            .updatedAt(NOW)
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(subset));
  }

  private Feature feature(long id, FeatureStatus status) {
    return Feature.builder()
        .id(SnowflakeId.of(id))
        .name("Feature " + id)
        .status(status)
        .scrumTeamId(TEAM_ID)
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  private Feature featureAt(long id, FeatureStatus status, LocalDateTime updatedAt) {
    return Feature.builder()
        .id(SnowflakeId.of(id))
        .name("Feature " + id)
        .status(status)
        .scrumTeamId(TEAM_ID)
        .createdAt(updatedAt)
        .updatedAt(updatedAt)
        .build();
  }

  private BacklogItem item(long id, BacklogItemStatus status) {
    return BacklogItem.builder()
        .id(SnowflakeId.of(id))
        .title("Item " + id)
        .creatorName("Creator")
        .scrumTeamId(TEAM_ID)
        .status(status)
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  private FeatureBacklogItem association(long featureId, long backlogItemId) {
    return FeatureBacklogItem.builder()
        .featureId(SnowflakeId.of(featureId))
        .backlogItemId(SnowflakeId.of(backlogItemId))
        .createdAt(NOW)
        .build();
  }

  private BacklogItemRelation relation(
      long id, long sourceId, long targetId, BacklogItemRelationType type) {
    return BacklogItemRelation.builder()
        .id(SnowflakeId.of(id))
        .sourceItemId(SnowflakeId.of(sourceId))
        .targetItemId(SnowflakeId.of(targetId))
        .relationType(type)
        .createdBy(SnowflakeId.of(1001L))
        .createdAt(NOW)
        .build();
  }

  private void stubFeatureItems(Feature feature, List<BacklogItem> items) {
    when(featureBacklogItemRepository.findByFeatureId(feature.getId()))
        .thenReturn(
            items.stream().map(i -> association(feature.getId().value(), i.getId().value())).toList());
    when(backlogItemRepository.findAllById(any())).thenReturn(items);
    for (BacklogItem item : items) {
      when(backlogItemRelationRepository.findBySourceItemId(item.getId())).thenReturn(List.of());
    }
  }

  @Test
  @DisplayName("チームメンバーがダッシュボードを取得したとき、FeatureごとのStory総数・完了数・進行中数・未着手数が返る")
  void returnsStoryCountsPerFeature() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.IN_PROGRESS);
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(feature));
    stubFeatureItems(
        feature,
        List.of(
            item(1000L, BacklogItemStatus.DONE),
            item(1001L, BacklogItemStatus.DONE),
            item(1002L, BacklogItemStatus.IN_PROGRESS),
            item(1003L, BacklogItemStatus.ACCEPTED)));

    FeatureDashboardData result = service.getDashboard(TEAM_ID, MEMBER);

    assertThat(result.features()).hasSize(1);
    FeatureDashboardEntry entry = result.features().get(0);
    assertThat(entry.featureId()).isEqualTo(SnowflakeId.of(100L));
    assertThat(entry.storyTotalCount()).isEqualTo(4);
    assertThat(entry.storyCompletedCount()).isEqualTo(2);
    assertThat(entry.storyInProgressCount()).isEqualTo(1);
    assertThat(entry.storyPendingCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("ステークホルダーがダッシュボードを取得したとき、集計が返る")
  void stakeholderCanViewDashboard() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.PLANNED);
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(feature));
    stubFeatureItems(feature, List.of());

    FeatureDashboardData result = service.getDashboard(TEAM_ID, STAKEHOLDER);

    assertThat(result.totalFeatureCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("メンバーでもステークホルダーでもない従業員が取得したとき、権限例外が発生する")
  void outsiderIsDenied() {
    stubTeam();

    assertThatThrownBy(() -> service.getDashboard(TEAM_ID, OUTSIDER))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }

  @Test
  @DisplayName("存在しないチームのダッシュボードを取得したとき、IllegalArgumentExceptionが発生する")
  void unknownTeamIsRejected() {
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getDashboard(TEAM_ID, MEMBER))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("価値の実現状況は、Featureの状態が計画済みのとき未実現、進行中のとき実現中、完了のとき実現済みとなる")
  void valueRealizationDerivedFromFeatureStatus() {
    stubTeam();
    Feature planned = feature(100L, FeatureStatus.PLANNED);
    Feature inProgress = feature(101L, FeatureStatus.IN_PROGRESS);
    Feature done = feature(102L, FeatureStatus.DONE);
    when(featureRepository.findByScrumTeamId(TEAM_ID))
        .thenReturn(List.of(planned, inProgress, done));
    stubFeatureItems(planned, List.of());
    stubFeatureItems(inProgress, List.of());
    stubFeatureItems(done, List.of());

    FeatureDashboardData result = service.getDashboard(TEAM_ID, PO);

    assertThat(result.features()).extracting(FeatureDashboardEntry::valueRealizationStatus)
        .containsExactly("未実現", "実現中", "実現済み");
    assertThat(result.features()).extracting(FeatureDashboardEntry::valueRealizationScore)
        .containsExactly(null, null, null);
  }

  @Test
  @DisplayName("依存関係は種別が依存の関連付けだけが数えられ、関連先が完了していないものが未解決として数えられる")
  void countsOnlyDependencyRelationsAndUnresolvedOnes() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.IN_PROGRESS);
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(feature));
    BacklogItem source = item(1000L, BacklogItemStatus.IN_PROGRESS);
    BacklogItem unresolvedTarget = item(2000L, BacklogItemStatus.IN_PROGRESS);
    BacklogItem resolvedTarget = item(2001L, BacklogItemStatus.DONE);
    stubFeatureItems(feature, List.of(source));
    when(backlogItemRepository.findAllById(any()))
        .thenReturn(List.of(source, unresolvedTarget, resolvedTarget));
    when(backlogItemRelationRepository.findBySourceItemId(source.getId()))
        .thenReturn(
            List.of(
                relation(3000L, 1000L, 2000L, BacklogItemRelationType.DEPENDENCY),
                relation(3001L, 1000L, 2001L, BacklogItemRelationType.DEPENDENCY),
                relation(3002L, 1000L, 2000L, BacklogItemRelationType.SIMILAR)));

    FeatureDashboardData result = service.getDashboard(TEAM_ID, MEMBER);

    FeatureDashboardEntry entry = result.features().get(0);
    assertThat(entry.dependencyCount()).isEqualTo(2);
    assertThat(entry.unresolvedDependencyCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("全Storyが完了し未解決の依存がないとき、提供準備状況は「提供準備完了」となる")
  void readinessIsReadyWhenAllStoriesDoneAndNoUnresolvedDependencies() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.DONE);
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(feature));
    stubFeatureItems(
        feature, List.of(item(1000L, BacklogItemStatus.DONE), item(1001L, BacklogItemStatus.DONE)));

    FeatureDashboardData result = service.getDashboard(TEAM_ID, MEMBER);

    assertThat(result.features().get(0).releaseReadinessStatus()).isEqualTo("提供準備完了");
  }

  @Test
  @DisplayName("全Storyが完了し未解決の依存があるとき、提供準備状況は「依存関係の解決待ち」となる")
  void readinessWaitsForDependenciesWhenAllStoriesDoneButUnresolvedRemain() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.DONE);
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(feature));
    BacklogItem source = item(1000L, BacklogItemStatus.DONE);
    BacklogItem target = item(2000L, BacklogItemStatus.IN_PROGRESS);
    stubFeatureItems(feature, List.of(source));
    when(backlogItemRepository.findAllById(any())).thenReturn(List.of(source, target));
    when(backlogItemRelationRepository.findBySourceItemId(source.getId()))
        .thenReturn(List.of(relation(3000L, 1000L, 2000L, BacklogItemRelationType.DEPENDENCY)));

    FeatureDashboardData result = service.getDashboard(TEAM_ID, MEMBER);

    assertThat(result.features().get(0).releaseReadinessStatus()).isEqualTo("依存関係の解決待ち");
  }

  @Test
  @DisplayName("未完了のStoryがあるとき、提供準備状況は「準備中」となる")
  void readinessIsPreparingWhenStoriesRemain() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.IN_PROGRESS);
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(feature));
    stubFeatureItems(
        feature,
        List.of(item(1000L, BacklogItemStatus.DONE), item(1001L, BacklogItemStatus.IN_PROGRESS)));

    FeatureDashboardData result = service.getDashboard(TEAM_ID, MEMBER);

    assertThat(result.features().get(0).releaseReadinessStatus()).isEqualTo("準備中");
  }

  @Test
  @DisplayName("概要として状態別のFeature数が返る")
  void returnsSummaryCountsByFeatureStatus() {
    stubTeam();
    Feature planned = feature(100L, FeatureStatus.PLANNED);
    Feature inProgress1 = feature(101L, FeatureStatus.IN_PROGRESS);
    Feature inProgress2 = feature(102L, FeatureStatus.IN_PROGRESS);
    Feature done = feature(103L, FeatureStatus.DONE);
    when(featureRepository.findByScrumTeamId(TEAM_ID))
        .thenReturn(List.of(planned, inProgress1, inProgress2, done));
    stubFeatureItems(planned, List.of());
    stubFeatureItems(inProgress1, List.of());
    stubFeatureItems(inProgress2, List.of());
    stubFeatureItems(done, List.of());

    FeatureDashboardData result = service.getDashboard(TEAM_ID, MEMBER);

    assertThat(result.totalFeatureCount()).isEqualTo(4);
    assertThat(result.plannedFeatureCount()).isEqualTo(1);
    assertThat(result.inProgressFeatureCount()).isEqualTo(2);
    assertThat(result.doneFeatureCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("Featureが登録されていないとき、空のダッシュボードが返る")
  void returnsEmptyDashboardWhenNoFeatures() {
    stubTeam();
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of());

    FeatureDashboardData result = service.getDashboard(TEAM_ID, MEMBER);

    assertThat(result.totalFeatureCount()).isEqualTo(0);
    assertThat(result.features()).isEmpty();
  }

  @Test
  @DisplayName("状態フィルタを指定したとき、一致する状態のFeatureだけが返る")
  void filtersByStatus() {
    stubTeam();
    Feature planned = feature(100L, FeatureStatus.PLANNED);
    Feature inProgress = feature(101L, FeatureStatus.IN_PROGRESS);
    Feature done = feature(102L, FeatureStatus.DONE);
    when(featureRepository.findByScrumTeamId(TEAM_ID))
        .thenReturn(List.of(planned, inProgress, done));
    stubFeatureItems(planned, List.of());
    stubFeatureItems(inProgress, List.of());
    stubFeatureItems(done, List.of());

    FeatureDashboardData result =
        service.getDashboard(
            TEAM_ID, MEMBER, new FeatureDashboardFilter(FeatureStatus.IN_PROGRESS, null, null));

    assertThat(result.features()).hasSize(1);
    assertThat(result.features().get(0).featureId()).isEqualTo(SnowflakeId.of(101L));
  }

  @Test
  @DisplayName("状態フィルタを指定したとき、総数と状態別カウントが絞り込み後の集合で返る")
  void summaryCountsReflectStatusFilter() {
    stubTeam();
    Feature planned = feature(100L, FeatureStatus.PLANNED);
    Feature inProgress1 = feature(101L, FeatureStatus.IN_PROGRESS);
    Feature inProgress2 = feature(102L, FeatureStatus.IN_PROGRESS);
    Feature done = feature(103L, FeatureStatus.DONE);
    when(featureRepository.findByScrumTeamId(TEAM_ID))
        .thenReturn(List.of(planned, inProgress1, inProgress2, done));
    stubFeatureItems(planned, List.of());
    stubFeatureItems(inProgress1, List.of());
    stubFeatureItems(inProgress2, List.of());
    stubFeatureItems(done, List.of());

    FeatureDashboardData result =
        service.getDashboard(
            TEAM_ID, MEMBER, new FeatureDashboardFilter(FeatureStatus.DONE, null, null));

    assertThat(result.totalFeatureCount()).isEqualTo(1);
    assertThat(result.plannedFeatureCount()).isEqualTo(0);
    assertThat(result.inProgressFeatureCount()).isEqualTo(0);
    assertThat(result.doneFeatureCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("期間の開始日を指定したとき、updatedAtが開始日以降のFeatureだけが返る")
  void filtersByUpdatedFrom() {
    stubTeam();
    Feature before = featureAt(100L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 11, 14, 23, 59));
    Feature boundary = featureAt(101L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 11, 15, 0, 0));
    Feature after = featureAt(102L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 12, 1, 10, 0));
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(before, boundary, after));
    stubFeatureItems(before, List.of());
    stubFeatureItems(boundary, List.of());
    stubFeatureItems(after, List.of());

    FeatureDashboardData result =
        service.getDashboard(
            TEAM_ID,
            MEMBER,
            new FeatureDashboardFilter(null, LocalDate.of(2026, 11, 15), null));

    assertThat(result.features())
        .extracting(FeatureDashboardEntry::featureId)
        .containsExactly(SnowflakeId.of(101L), SnowflakeId.of(102L));
  }

  @Test
  @DisplayName("期間の終了日を指定したとき、updatedAtが終了日以前のFeatureだけが返る")
  void filtersByUpdatedTo() {
    stubTeam();
    Feature before = featureAt(100L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 11, 14, 23, 59));
    Feature boundary = featureAt(101L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 11, 15, 23, 59));
    Feature after = featureAt(102L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 12, 1, 10, 0));
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(before, boundary, after));
    stubFeatureItems(before, List.of());
    stubFeatureItems(boundary, List.of());
    stubFeatureItems(after, List.of());

    FeatureDashboardData result =
        service.getDashboard(
            TEAM_ID,
            MEMBER,
            new FeatureDashboardFilter(null, null, LocalDate.of(2026, 11, 15)));

    assertThat(result.features())
        .extracting(FeatureDashboardEntry::featureId)
        .containsExactly(SnowflakeId.of(100L), SnowflakeId.of(101L));
  }

  @Test
  @DisplayName("期間の開始日と終了日を指定したとき、範囲内のFeatureだけが返る")
  void filtersByUpdatedRange() {
    stubTeam();
    Feature before = featureAt(100L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 11, 1, 10, 0));
    Feature inside = featureAt(101L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 11, 15, 10, 0));
    Feature after = featureAt(102L, FeatureStatus.PLANNED, LocalDateTime.of(2026, 11, 25, 10, 0));
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(before, inside, after));
    stubFeatureItems(before, List.of());
    stubFeatureItems(inside, List.of());
    stubFeatureItems(after, List.of());

    FeatureDashboardData result =
        service.getDashboard(
            TEAM_ID,
            MEMBER,
            new FeatureDashboardFilter(
                null, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 20)));

    assertThat(result.features())
        .extracting(FeatureDashboardEntry::featureId)
        .containsExactly(SnowflakeId.of(101L));
  }

  @Test
  @DisplayName("状態と期間を組み合わせたとき、両方に一致するFeatureだけが返る")
  void filtersByStatusAndPeriod() {
    stubTeam();
    Feature match = featureAt(100L, FeatureStatus.IN_PROGRESS, LocalDateTime.of(2026, 11, 15, 10, 0));
    Feature wrongPeriod =
        featureAt(101L, FeatureStatus.IN_PROGRESS, LocalDateTime.of(2026, 11, 1, 10, 0));
    Feature wrongStatus = featureAt(102L, FeatureStatus.DONE, LocalDateTime.of(2026, 11, 15, 10, 0));
    when(featureRepository.findByScrumTeamId(TEAM_ID))
        .thenReturn(List.of(match, wrongPeriod, wrongStatus));
    stubFeatureItems(match, List.of());
    stubFeatureItems(wrongPeriod, List.of());
    stubFeatureItems(wrongStatus, List.of());

    FeatureDashboardData result =
        service.getDashboard(
            TEAM_ID,
            MEMBER,
            new FeatureDashboardFilter(
                FeatureStatus.IN_PROGRESS, LocalDate.of(2026, 11, 10), null));

    assertThat(result.features())
        .extracting(FeatureDashboardEntry::featureId)
        .containsExactly(SnowflakeId.of(100L));
  }

  @Test
  @DisplayName("フィルタ未指定のとき、全Featureが返る")
  void noFilterReturnsAll() {
    stubTeam();
    Feature planned = feature(100L, FeatureStatus.PLANNED);
    Feature done = feature(101L, FeatureStatus.DONE);
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(planned, done));
    stubFeatureItems(planned, List.of());
    stubFeatureItems(done, List.of());

    FeatureDashboardData result = service.getDashboard(TEAM_ID, MEMBER, FeatureDashboardFilter.none());

    assertThat(result.totalFeatureCount()).isEqualTo(2);
    assertThat(result.features()).hasSize(2);
  }

  @Test
  @DisplayName("期間の開始日が終了日より後のとき、IllegalArgumentExceptionが発生する")
  void rejectsInvertedPeriod() {
    stubTeam();

    assertThatThrownBy(
            () ->
                service.getDashboard(
                    TEAM_ID,
                    MEMBER,
                    new FeatureDashboardFilter(
                        null, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1))))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("フィルタに一致するFeatureがないとき、空の一覧と総数0が返る")
  void returnsEmptyWhenNoFeatureMatches() {
    stubTeam();
    Feature planned = feature(100L, FeatureStatus.PLANNED);
    when(featureRepository.findByScrumTeamId(TEAM_ID)).thenReturn(List.of(planned));
    stubFeatureItems(planned, List.of());

    FeatureDashboardData result =
        service.getDashboard(
            TEAM_ID, MEMBER, new FeatureDashboardFilter(FeatureStatus.DONE, null, null));

    assertThat(result.totalFeatureCount()).isEqualTo(0);
    assertThat(result.features()).isEmpty();
  }

  @Test
  @DisplayName("メンバーがFeatureの進捗レポートを生成したとき、基本情報・開発進捗・価値実現・提供準備・依存関係・リリース見通しを含むCSVとなる")
  void generatesProgressReportCsv() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.IN_PROGRESS);
    when(featureRepository.findById(SnowflakeId.of(100L))).thenReturn(Optional.of(feature));
    stubFeatureItems(
        feature,
        List.of(item(1000L, BacklogItemStatus.DONE), item(1001L, BacklogItemStatus.IN_PROGRESS)));

    String report = service.generateProgressReport(SnowflakeId.of(100L), MEMBER);

    assertThat(report).contains("Feature進捗レポート");
    assertThat(report).contains("Feature名,Feature 100");
    assertThat(report).contains("状態,進行中");
    assertThat(report).contains("出力日時,2026-12-02T22:00");
    assertThat(report).contains("開発進捗（Story総数）,2");
    assertThat(report).contains("開発進捗（完了）,1");
    assertThat(report).contains("開発進捗（進行中）,1");
    assertThat(report).contains("開発進捗（未着手）,0");
    assertThat(report).contains("価値の実現状況,実現中");
    assertThat(report).contains("提供準備状況,準備中");
    assertThat(report).contains("依存関係（総数）,0");
    assertThat(report).contains("依存関係（未解決）,0");
    assertThat(report).contains("リリース見通し,開発完了後に提供可能");
  }

  @Test
  @DisplayName("Feature名にカンマと引用符が含まれるとき、CSVでは引用符で囲まれ引用符が二重化される")
  void escapesCsvValues() {
    stubTeam();
    Feature feature =
        Feature.builder()
            .id(SnowflakeId.of(100L))
            .name("Feature, \"100\"")
            .status(FeatureStatus.PLANNED)
            .scrumTeamId(TEAM_ID)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build();
    when(featureRepository.findById(SnowflakeId.of(100L))).thenReturn(Optional.of(feature));
    stubFeatureItems(feature, List.of());

    String report = service.generateProgressReport(SnowflakeId.of(100L), MEMBER);

    assertThat(report).contains("Feature名,\"Feature, \"\"100\"\"\"");
  }

  @Test
  @DisplayName("全Storyが完了し未解決の依存がないとき、リリース見通しは提供可能となる")
  void releaseOutlookReadyWhenAllStoriesDone() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.IN_PROGRESS);
    when(featureRepository.findById(SnowflakeId.of(100L))).thenReturn(Optional.of(feature));
    stubFeatureItems(feature, List.of(item(1000L, BacklogItemStatus.DONE)));

    String report = service.generateProgressReport(SnowflakeId.of(100L), MEMBER);

    assertThat(report).contains("提供準備状況,提供準備完了");
    assertThat(report).contains("リリース見通し,提供可能");
  }

  @Test
  @DisplayName("全Storyが完了しても未解決の依存があるとき、リリース見通しは依存関係の解決後に提供可能となる")
  void releaseOutlookBlockedByUnresolvedDependency() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.IN_PROGRESS);
    when(featureRepository.findById(SnowflakeId.of(100L))).thenReturn(Optional.of(feature));
    BacklogItem doneItem = item(1000L, BacklogItemStatus.DONE);
    BacklogItem targetItem = item(1001L, BacklogItemStatus.ACCEPTED);
    when(featureBacklogItemRepository.findByFeatureId(feature.getId()))
        .thenReturn(List.of(association(100L, 1000L)));
    when(backlogItemRepository.findAllById(any())).thenReturn(List.of(doneItem, targetItem));
    when(backlogItemRelationRepository.findBySourceItemId(doneItem.getId()))
        .thenReturn(List.of(relation(9000L, 1000L, 1001L, BacklogItemRelationType.DEPENDENCY)));

    String report = service.generateProgressReport(SnowflakeId.of(100L), MEMBER);

    assertThat(report).contains("依存関係（総数）,1");
    assertThat(report).contains("依存関係（未解決）,1");
    assertThat(report).contains("提供準備状況,依存関係の解決待ち");
    assertThat(report).contains("リリース見通し,依存関係の解決後に提供可能");
  }

  @Test
  @DisplayName("権限のない従業員がFeatureの進捗レポートを生成したとき、権限例外が発生する")
  void reportDeniedForOutsider() {
    stubTeam();
    Feature feature = feature(100L, FeatureStatus.IN_PROGRESS);
    when(featureRepository.findById(SnowflakeId.of(100L))).thenReturn(Optional.of(feature));

    assertThatThrownBy(() -> service.generateProgressReport(SnowflakeId.of(100L), OUTSIDER))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }

  @Test
  @DisplayName("存在しないFeatureの進捗レポートを生成したとき、IllegalArgumentExceptionが発生する")
  void reportRejectedForUnknownFeature() {
    when(featureRepository.findById(SnowflakeId.of(100L))).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.generateProgressReport(SnowflakeId.of(100L), MEMBER))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
