package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardEntry;
import undecided.agiloom.requirementBacklog.spi.FeatureStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** FeatureダッシュボードのFeature単位のAPI応答（INF-BL-22）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class FeatureDashboardEntryResponse {
  private SnowflakeId featureId;
  private String featureName;
  private FeatureStatus status;
  private String statusLabel;
  private int storyTotalCount;
  private int storyCompletedCount;
  private int storyInProgressCount;
  private int storyPendingCount;
  private String valueRealizationStatus;
  @Nullable private Double valueRealizationScore;
  private String releaseReadinessStatus;
  @Nullable private Double releaseReadinessScore;
  private int dependencyCount;
  private int unresolvedDependencyCount;
  private LocalDateTime updatedAt;

  static FeatureDashboardEntryResponse from(FeatureDashboardEntry entry) {
    return FeatureDashboardEntryResponse.builder()
        .featureId(entry.featureId())
        .featureName(entry.featureName())
        .status(entry.status())
        .statusLabel(entry.status().label())
        .storyTotalCount(entry.storyTotalCount())
        .storyCompletedCount(entry.storyCompletedCount())
        .storyInProgressCount(entry.storyInProgressCount())
        .storyPendingCount(entry.storyPendingCount())
        .valueRealizationStatus(entry.valueRealizationStatus())
        .valueRealizationScore(entry.valueRealizationScore())
        .releaseReadinessStatus(entry.releaseReadinessStatus())
        .releaseReadinessScore(entry.releaseReadinessScore())
        .dependencyCount(entry.dependencyCount())
        .unresolvedDependencyCount(entry.unresolvedDependencyCount())
        .updatedAt(entry.updatedAt())
        .build();
  }
}
