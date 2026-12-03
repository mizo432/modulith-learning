package undecided.agiloom.requirementBacklog.internal;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardData;
import undecided.agiloom.requirementBacklog.internal.FeatureDashboardQueryService.FeatureDashboardFilter;
import undecided.agiloom.requirementBacklog.spi.FeatureStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Featureダッシュボードの照会API（UC-BL-026、フィルタはUC-BL-027、レポート出力はUC-BL-029）。 */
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

  /**
   * Featureの進捗レポート（CSV）を出力します（UC-BL-029）。
   *
   * <p>CSVはUTF-8（BOM付き）で返し、Excelでそのまま開けるようにします。
   */
  @GetMapping("/api/v1/features/{featureId}/progress-report")
  ResponseEntity<byte[]> getProgressReport(
      @PathVariable String featureId, @RequestParam String actorEmployeeId) {
    String csv =
        featureDashboardQueryService.generateProgressReport(idOf(featureId), idOf(actorEmployeeId));
    byte[] body = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
    return ResponseEntity.ok()
        .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"feature-progress-report-" + featureId + ".csv\"")
        .body(body);
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
