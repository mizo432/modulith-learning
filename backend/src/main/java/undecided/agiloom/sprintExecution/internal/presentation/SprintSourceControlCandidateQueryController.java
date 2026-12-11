package undecided.agiloom.sprintExecution.internal.presentation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.internal.query.SprintSourceControlCandidateQueryService;

/** ES-03 から関連付け候補を取得するクエリ系API（UC-SP-018、SCR-015 Sprint Board）。 */
@RestController
public class SprintSourceControlCandidateQueryController {

  private final SprintSourceControlCandidateQueryService candidateQueryService;

  public SprintSourceControlCandidateQueryController(
      SprintSourceControlCandidateQueryService candidateQueryService) {
    this.candidateQueryService = candidateQueryService;
  }

  /** 選択した Sprint Backlog項目に関連付けられるコミット・ブランチ・PR の候補を取得する。 */
  @GetMapping(
      "/api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/source-control-candidates")
  public ResponseEntity<SprintSourceControlCandidatesResponse> fetchCandidates(
      @PathVariable String sprintId,
      @PathVariable String sprintBacklogItemId,
      @RequestParam SourceControlLinkType linkType) {
    return ResponseEntity.ok(
        SprintSourceControlCandidatesResponse.from(
            candidateQueryService.fetch(
                RequestIds.of(sprintId), RequestIds.of(sprintBacklogItemId), linkType)));
  }
}
