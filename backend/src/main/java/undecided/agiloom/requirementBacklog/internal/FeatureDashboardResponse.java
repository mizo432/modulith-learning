package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardData;

/** FeatureダッシュボードのAPI応答（UC-BL-026、SCR-012）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class FeatureDashboardResponse {
  private String scrumTeamId;
  private int totalFeatureCount;
  private int plannedFeatureCount;
  private int inProgressFeatureCount;
  private int doneFeatureCount;
  private List<FeatureDashboardEntryResponse> features;

  static FeatureDashboardResponse from(FeatureDashboardData data) {
    return FeatureDashboardResponse.builder()
        .scrumTeamId(String.valueOf(data.scrumTeamId().value()))
        .totalFeatureCount(data.totalFeatureCount())
        .plannedFeatureCount(data.plannedFeatureCount())
        .inProgressFeatureCount(data.inProgressFeatureCount())
        .doneFeatureCount(data.doneFeatureCount())
        .features(data.features().stream().map(FeatureDashboardEntryResponse::from).toList())
        .build();
  }
}
