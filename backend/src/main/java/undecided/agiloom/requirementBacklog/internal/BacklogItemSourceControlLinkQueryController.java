package undecided.agiloom.requirementBacklog.internal;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理情報リンクの一覧を取得するクエリコントローラ（UC-BL-025）。 */
@RestController
class BacklogItemSourceControlLinkQueryController {

  private final SourceControlLinkQueryService queryService;

  BacklogItemSourceControlLinkQueryController(SourceControlLinkQueryService queryService) {
    this.queryService = queryService;
  }

  @GetMapping("/api/v1/backlog-items/{backlogItemId}/source-control-links")
  @Transactional(readOnly = true)
  BacklogItemSourceControlLinksResponse getSourceControlLinks(
      @PathVariable String backlogItemId, @RequestParam String actorEmployeeId) {
    return queryService.getLinks(idOf(backlogItemId), idOf(actorEmployeeId));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
