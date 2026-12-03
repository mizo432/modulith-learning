package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardData;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardFilter;
import undecided.agiloom.requirementBacklog.spi.FeatureStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Featureダッシュボードの照会API（UC-BL-026、フィルタはUC-BL-027）。 */
@RestController
class FeatureDashboardQueryController {

  private final FeatureDashboardQueryService featureDashboardQueryService;

  FeatureDashboardQueryController(FeatureDashboardQueryService featureDashboardQueryService) {
    this.featureDashboardQueryService = featureDashboardQueryService;
  }

  @GetMapping("/api/v1/features/dashboard")
  ResponseEntity<FeatureDashboardResponse> getDashboard(
      @RequestParam String scrumTeamId,
      @RequestParam String actorEmployeeId,
      @RequestParam(required = false) FeatureStatus status,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate updatedFrom,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate updatedTo) {
    FeatureDashboardData data =
        featureDashboardQueryService.getDashboard(
            idOf(scrumTeamId),
            idOf(actorEmployeeId),
            new FeatureDashboardFilter(status, updatedFrom, updatedTo));
    return ResponseEntity.ok(FeatureDashboardResponse.from(data));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
