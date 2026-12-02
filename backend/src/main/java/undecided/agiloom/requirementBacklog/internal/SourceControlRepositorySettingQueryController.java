package undecided.agiloom.requirementBacklog.internal;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理リポジトリ設定を取得するクエリコントローラ（UC-BL-025、Issue #1131）。 */
@RestController
class SourceControlRepositorySettingQueryController {

  private final SourceControlRepositorySettingQueryService queryService;

  SourceControlRepositorySettingQueryController(
      SourceControlRepositorySettingQueryService queryService) {
    this.queryService = queryService;
  }

  @GetMapping("/api/v1/scrum-teams/{scrumTeamId}/source-control-repository-setting")
  @Transactional(readOnly = true)
  ResponseEntity<SourceControlRepositorySettingResponse> getSetting(
      @PathVariable String scrumTeamId, @RequestParam String actorEmployeeId) {
    return ResponseEntity.ok(queryService.getSetting(idOf(scrumTeamId), idOf(actorEmployeeId)));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
