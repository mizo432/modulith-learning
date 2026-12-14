package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 成功指標の参照系API（UC-AD-012 成功指標を参照する）。 */
@RestController
class ReleaseSuccessMetricQueryController {

  private final ReleaseSuccessMetricQueryService releaseSuccessMetricQueryService;

  ReleaseSuccessMetricQueryController(
      ReleaseSuccessMetricQueryService releaseSuccessMetricQueryService) {
    this.releaseSuccessMetricQueryService = releaseSuccessMetricQueryService;
  }

  /**
   * 成功指標の一覧を返す（UC-AD-012 基本フロー2）。基本フローに計画を選ぶ手順がないため、計画の下ではなく全件を返す。成功指標が
   * なければ空の配列を返す。
   */
  @GetMapping("/api/v1/release-success-metrics")
  public ResponseEntity<List<ReleaseSuccessMetricResponse>> listSuccessMetrics() {
    return ResponseEntity.ok(
        releaseSuccessMetricQueryService.findAll().stream()
            .map(ReleaseSuccessMetricResponse::from)
            .toList());
  }

  /**
   * 成功指標を返す（UC-AD-012 基本フロー3・4）。推移として状態・作成日時・更新日時を含む（docs/plans/issue-785-plan.md V2）。
   * 更新 API と同じパスにする。計画または計画に属する成功指標が存在しなければ 404。
   */
  @GetMapping("/api/v1/release-plans/{releasePlanId}/success-metrics/{successMetricId}")
  public ResponseEntity<ReleaseSuccessMetricResponse> getSuccessMetric(
      @PathVariable String releasePlanId, @PathVariable String successMetricId) {
    return ResponseEntity.ok(
        ReleaseSuccessMetricResponse.from(
            releaseSuccessMetricQueryService.getByReleasePlanIdAndId(
                RequestIds.of(releasePlanId), RequestIds.of(successMetricId))));
  }
}
