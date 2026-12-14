package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** デプロイ結果の参照系API（UC-AD-008 デプロイ結果を参照する）。 */
@RestController
class DeployResultQueryController {

  private final DeployResultQueryService deployResultQueryService;

  DeployResultQueryController(DeployResultQueryService deployResultQueryService) {
    this.deployResultQueryService = deployResultQueryService;
  }

  /**
   * デプロイ結果の一覧を返す（UC-AD-008 基本フロー2）。基本フローに計画を選ぶ手順がないため、計画の下ではなく全件を返す。デプロイ結果が
   * なければ空の配列を返す。
   */
  @GetMapping("/api/v1/deploy-results")
  public ResponseEntity<List<DeployResultResponse>> listDeployResults() {
    return ResponseEntity.ok(
        deployResultQueryService.findAll().stream().map(DeployResultResponse::from).toList());
  }

  /**
   * デプロイ結果を返す（UC-AD-008 基本フロー3・4）。計画とデプロイ結果は多対1で、デプロイ結果は自身の ID で特定できるため、計画の ID を
   * パスに含めない。存在しなければ 404。
   */
  @GetMapping("/api/v1/deploy-results/{deployResultId}")
  public ResponseEntity<DeployResultResponse> getDeployResult(
      @PathVariable String deployResultId) {
    return ResponseEntity.ok(
        DeployResultResponse.from(deployResultQueryService.getById(RequestIds.of(deployResultId))));
  }
}
