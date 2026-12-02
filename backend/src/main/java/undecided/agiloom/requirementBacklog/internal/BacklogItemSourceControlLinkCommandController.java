package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理情報の関連付け・解除を行うコマンドコントローラ（UC-BL-025）。 */
@RestController
class BacklogItemSourceControlLinkCommandController {

  private final LinkSourceControlInfoCommandService linkService;
  private final UnlinkSourceControlInfoCommandService unlinkService;
  private final SourceControlLinkQueryService queryService;

  BacklogItemSourceControlLinkCommandController(
      LinkSourceControlInfoCommandService linkService,
      UnlinkSourceControlInfoCommandService unlinkService,
      SourceControlLinkQueryService queryService) {
    this.linkService = linkService;
    this.unlinkService = unlinkService;
    this.queryService = queryService;
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/source-control-links")
  ResponseEntity<BacklogItemSourceControlLinksResponse> linkSourceControlInfo(
      @PathVariable String backlogItemId, @Valid @RequestBody LinkSourceControlInfoRequest request) {
    SnowflakeId itemId = idOf(backlogItemId);
    linkService.execute(
        LinkSourceControlInfoCommand.builder()
            .backlogItemId(itemId)
            .linkType(request.getLinkType())
            .identifier(request.getIdentifier())
            .url(request.getUrl())
            .title(request.getTitle())
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(queryService.getLinks(itemId, request.getActorEmployeeId()));
  }

  @DeleteMapping("/api/v1/backlog-items/{backlogItemId}/source-control-links/{linkId}")
  ResponseEntity<BacklogItemSourceControlLinksResponse> unlinkSourceControlInfo(
      @PathVariable String backlogItemId,
      @PathVariable String linkId,
      @Valid @RequestBody UnlinkSourceControlInfoRequest request) {
    SnowflakeId itemId = idOf(backlogItemId);
    unlinkService.execute(
        UnlinkSourceControlInfoCommand.builder()
            .backlogItemId(itemId)
            .linkId(idOf(linkId))
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(queryService.getLinks(itemId, request.getActorEmployeeId()));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
