package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 仮説検証の参照系API（UC-AD-014 仮説検証結果を参照する）。 */
@RestController
class HypothesisVerificationQueryController {

  private final HypothesisVerificationQueryService hypothesisVerificationQueryService;

  HypothesisVerificationQueryController(
      HypothesisVerificationQueryService hypothesisVerificationQueryService) {
    this.hypothesisVerificationQueryService = hypothesisVerificationQueryService;
  }

  /**
   * 仮説検証の一覧を返す（UC-AD-014 基本フロー2）。基本フローに計画を選ぶ手順がないため、計画の下ではなく全件を返す。仮説検証が
   * なければ空の配列を返す。
   */
  @GetMapping("/api/v1/hypothesis-verifications")
  public ResponseEntity<List<HypothesisVerificationResponse>> listHypothesisVerifications() {
    return ResponseEntity.ok(
        hypothesisVerificationQueryService.findAll().stream()
            .map(HypothesisVerificationResponse::from)
            .toList());
  }

  /**
   * 仮説検証を返す（UC-AD-014 基本フロー3・4）。仮説・期待結果・検証結果・状態を含む。記録 API と同じ計画の下のパスにする。
   * 計画または計画に属する仮説検証が存在しなければ 404。
   */
  @GetMapping(
      "/api/v1/release-plans/{releasePlanId}/hypothesis-verifications/{hypothesisVerificationId}")
  public ResponseEntity<HypothesisVerificationResponse> getHypothesisVerification(
      @PathVariable String releasePlanId, @PathVariable String hypothesisVerificationId) {
    return ResponseEntity.ok(
        HypothesisVerificationResponse.from(
            hypothesisVerificationQueryService.getByReleasePlanIdAndId(
                RequestIds.of(releasePlanId), RequestIds.of(hypothesisVerificationId))));
  }
}
