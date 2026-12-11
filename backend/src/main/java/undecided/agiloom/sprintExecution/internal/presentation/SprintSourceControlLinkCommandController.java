package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.LinkSprintSourceControlInfoCommand;
import undecided.agiloom.sprintExecution.internal.command.LinkSprintSourceControlInfoCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintSourceControlLinkQueryService;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理情報のコマンド系API（UC-SP-018 ソース管理情報を関連付ける、SCR-015 Sprint Board）。 */
@RestController
public class SprintSourceControlLinkCommandController {

  private final LinkSprintSourceControlInfoCommandService commandService;
  private final SprintSourceControlLinkQueryService linkQueryService;

  public SprintSourceControlLinkCommandController(
      LinkSprintSourceControlInfoCommandService commandService,
      SprintSourceControlLinkQueryService linkQueryService) {
    this.commandService = commandService;
    this.linkQueryService = linkQueryService;
  }

  /** 選択した Sprint Backlog項目に、ES-03 のコミット・ブランチ・PR を関連付ける。 */
  @PostMapping(
      "/api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/source-control-links")
  public ResponseEntity<SprintSourceControlLinkResponse> link(
      @PathVariable String sprintId,
      @PathVariable String sprintBacklogItemId,
      @Valid @RequestBody LinkSprintSourceControlInfoRequest request) {
    LinkSprintSourceControlInfoCommand command =
        LinkSprintSourceControlInfoCommand.builder()
            .sprintId(RequestIds.of(sprintId))
            .sprintBacklogItemId(RequestIds.of(sprintBacklogItemId))
            .linkType(request.getLinkType())
            .identifier(request.getIdentifier())
            .actorEmployeeId(RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = commandService.execute(command);
    SprintBacklogItemSourceControlLink link = linkQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(SprintSourceControlLinkResponse.from(link));
  }
}
