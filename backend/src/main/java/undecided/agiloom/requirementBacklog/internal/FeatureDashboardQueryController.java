package undecided.agiloom.requirementBacklog.internal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardData;
import undecided.supporting.snowflake.SnowflakeId;

/** Featureダッシュボードの照会API（UC-BL-026）。 */
@RestController
class FeatureDashboardQueryController {

  private final FeatureDashboardQueryService featureDashboardQueryService;

  FeatureDashboardQueryController(FeatureDashboardQueryService featureDashboardQueryService) {
    this.featureDashboardQueryService = featureDashboardQueryService;
  }

  @GetMapping("/api/v1/features/dashboard")
  ResponseEntity<FeatureDashboardResponse> getDashboard(
      @RequestParam String scrumTeamId, @RequestParam String actorEmployeeId) {
    FeatureDashboardData data =
        featureDashboardQueryService.getDashboard(idOf(scrumTeamId), idOf(actorEmployeeId));
    return ResponseEntity.ok(FeatureDashboardResponse.from(data));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
