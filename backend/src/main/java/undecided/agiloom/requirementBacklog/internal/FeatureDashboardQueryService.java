package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.FeatureStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Featureダッシュボードの集計クエリサービス（UC-BL-026、INF-BL-22）。
 *
 * <p>集計は読み取り時に計算し、永続化しない。
 */
@Service
@Transactional(readOnly = true)
class FeatureDashboardQueryService {

  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final FeatureRepository featureRepository;
  private final FeatureBacklogItemRepository featureBacklogItemRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final BacklogItemRelationRepository backlogItemRelationRepository;

  FeatureDashboardQueryService(
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull FeatureRepository featureRepository,
      @NonNull FeatureBacklogItemRepository featureBacklogItemRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull BacklogItemRelationRepository backlogItemRelationRepository) {
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.featureRepository = featureRepository;
    this.featureBacklogItemRepository = featureBacklogItemRepository;
    this.backlogItemRepository = backlogItemRepository;
    this.backlogItemRelationRepository = backlogItemRelationRepository;
  }

  /**
   * チームのFeatureダッシュボード集計を取得します。
   *
   * @param scrumTeamId スクラムチームID
   * @param actorEmployeeId 取得する従業員のID
   * @return ダッシュボード集計
   */
  public FeatureDashboardData getDashboard(
      @NonNull SnowflakeId scrumTeamId, @NonNull String actorEmployeeId) {
    throw new UnsupportedOperationException("Not implemented yet");
  }

  /** ダッシュボード全体の集計データ。 */
  public record FeatureDashboardData(
      SnowflakeId scrumTeamId,
      int totalFeatureCount,
      int plannedFeatureCount,
      int inProgressFeatureCount,
      int doneFeatureCount,
      List<FeatureDashboardEntry> features) {}

  /** Feature単位の集計データ（INF-BL-22）。 */
  public record FeatureDashboardEntry(
      SnowflakeId featureId,
      String featureName,
      FeatureStatus status,
      int storyTotalCount,
      int storyCompletedCount,
      int storyInProgressCount,
      int storyPendingCount,
      String valueRealizationStatus,
      @Nullable Double valueRealizationScore,
      String releaseReadinessStatus,
      @Nullable Double releaseReadinessScore,
      int dependencyCount,
      int unresolvedDependencyCount,
      LocalDateTime updatedAt) {}
}
