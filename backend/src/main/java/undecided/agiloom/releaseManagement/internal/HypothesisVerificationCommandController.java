package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説検証（INF-AD-06）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class HypothesisVerificationCommandController {

  private final VerifyHypothesisCommandService verifyHypothesisCommandService;
  private final HypothesisVerificationQueryService hypothesisVerificationQueryService;

  HypothesisVerificationCommandController(
      VerifyHypothesisCommandService verifyHypothesisCommandService,
      HypothesisVerificationQueryService hypothesisVerificationQueryService) {
    this.verifyHypothesisCommandService = verifyHypothesisCommandService;
    this.hypothesisVerificationQueryService = hypothesisVerificationQueryService;
  }

  /**
   * リリース計画に仮説検証を記録し、201 で登録した仮説検証を返す（UC-AD-013）。計画と仮説検証は多対1のため、計画の下の複数形の
   * パスにする。AG-01 の仮説の API（/api/v1/hypotheses）とは別のパスにする（docs/plans/issue-786-plan.md H11）。
   */
  @PostMapping("/api/v1/release-plans/{releasePlanId}/hypothesis-verifications")
  public ResponseEntity<HypothesisVerificationResponse> verifyHypothesis(
      @PathVariable String releasePlanId, @Valid @RequestBody VerifyHypothesisRequest request) {
    VerifyHypothesisCommand command =
        new VerifyHypothesisCommand(
            RequestIds.of(releasePlanId),
            Objects.requireNonNull(request.getHypothesisName()),
            Objects.requireNonNull(request.getHypothesisContent()),
            Objects.requireNonNull(request.getExpectedResult()),
            request.getVerificationResult(),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = verifyHypothesisCommandService.execute(command);
    HypothesisVerification verification =
        hypothesisVerificationQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(HypothesisVerificationResponse.from(verification));
  }
}
