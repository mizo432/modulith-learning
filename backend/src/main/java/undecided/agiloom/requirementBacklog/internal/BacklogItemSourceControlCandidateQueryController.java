package undecided.agiloom.requirementBacklog.internal;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

/** ES-03 から関連付け候補を取得するクエリコントローラ（UC-BL-025、Issue #1131）。 */
@RestController
class BacklogItemSourceControlCandidateQueryController {

  private final FetchSourceControlCandidatesQueryService queryService;

  BacklogItemSourceControlCandidateQueryController(
      FetchSourceControlCandidatesQueryService queryService) {
    this.queryService = queryService;
  }

  @GetMapping("/api/v1/backlog-items/{backlogItemId}/source-control-candidates")
  @Transactional(readOnly = true)
  ResponseEntity<SourceControlCandidatesResponse> fetchCandidates(
      @PathVariable String backlogItemId,
      @RequestParam SourceControlLinkType linkType,
      @RequestParam String actorEmployeeId) {
    return ResponseEntity.ok(
        queryService.fetch(idOf(backlogItemId), linkType, idOf(actorEmployeeId)));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
