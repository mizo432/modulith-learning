package undecided.agiloom.sprintExecution.internal.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.query.BuildDeployStatusQueryService;
import undecided.supporting.snowflake.SnowflakeId;

/** ビルド・デプロイ状況の参照系API（UC-SP-019 ビルド・デプロイ状況を確認する）。 */
@RestController
public class BuildDeployStatusQueryController {

  private final BuildDeployStatusQueryService buildDeployStatusQueryService;

  public BuildDeployStatusQueryController(
      BuildDeployStatusQueryService buildDeployStatusQueryService) {
    this.buildDeployStatusQueryService = buildDeployStatusQueryService;
  }

  /** Sprint Backlog 項目のビルド・デプロイ状況を ES-04 から取得して返す。 */
  @GetMapping(
      "/api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/build-deploy-status")
  public ResponseEntity<BuildDeployStatusResponse> getBuildDeployStatus(
      @PathVariable String sprintId, @PathVariable String sprintBacklogItemId) {
    SnowflakeId sprint = Ids.of(sprintId);
    SnowflakeId item = Ids.of(sprintBacklogItemId);
    return ResponseEntity.ok(
        BuildDeployStatusResponse.from(
            sprint, item, buildDeployStatusQueryService.getBuildDeployStatus(sprint, item)));
  }
}
