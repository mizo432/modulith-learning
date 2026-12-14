package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.supporting.snowflake.SnowflakeId;

/** デプロイ結果の更新系API（UC-AD-007 デプロイを実行する）。 */
@RestController
class DeployResultCommandController {

  private final ExecuteDeployCommandService executeDeployCommandService;
  private final DeployResultQueryService deployResultQueryService;

  DeployResultCommandController(
      ExecuteDeployCommandService executeDeployCommandService,
      DeployResultQueryService deployResultQueryService) {
    this.executeDeployCommandService = executeDeployCommandService;
    this.deployResultQueryService = deployResultQueryService;
  }

  /**
   * リリース計画に対してデプロイを実行し、201 で登録したデプロイ結果を返す。計画とデプロイ結果は多対1のため、計画の下の複数形のパスに
   * する。
   */
  @PostMapping("/api/v1/release-plans/{releasePlanId}/deploy-results")
  public ResponseEntity<DeployResultResponse> executeDeploy(
      @PathVariable String releasePlanId, @Valid @RequestBody ExecuteDeployRequest request) {
    ExecuteDeployCommand command =
        new ExecuteDeployCommand(
            RequestIds.of(releasePlanId),
            Objects.requireNonNull(request.getEnvironment()),
            Objects.requireNonNull(request.getDeployVersion()),
            request.getRollbackProcedure(),
            RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())));

    SnowflakeId id = executeDeployCommandService.execute(command);
    DeployResult result = deployResultQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(HttpStatus.CREATED).body(DeployResultResponse.from(result));
  }
}
