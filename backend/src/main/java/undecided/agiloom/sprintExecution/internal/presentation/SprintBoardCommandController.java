package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.MoveSprintBacklogItemCommand;
import undecided.agiloom.sprintExecution.internal.command.MoveSprintBacklogItemCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintBacklogItemQueryService;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Board（SCR-015）のコマンド系API（UC-SP-008 ボードを更新する）。 */
@RestController
public class SprintBoardCommandController {

  private final MoveSprintBacklogItemCommandService moveSprintBacklogItemCommandService;
  private final SprintBacklogItemQueryService sprintBacklogItemQueryService;

  public SprintBoardCommandController(
      MoveSprintBacklogItemCommandService moveSprintBacklogItemCommandService,
      SprintBacklogItemQueryService sprintBacklogItemQueryService) {
    this.moveSprintBacklogItemCommandService = moveSprintBacklogItemCommandService;
    this.sprintBacklogItemQueryService = sprintBacklogItemQueryService;
  }

  /** カンバンボード上で Sprint Backlog項目の状態を移動する。 */
  @PatchMapping("/api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/status")
  public ResponseEntity<SprintBacklogItemResponse> moveSprintBacklogItem(
      @PathVariable String sprintId,
      @PathVariable String sprintBacklogItemId,
      @Valid @RequestBody MoveSprintBacklogItemRequest request) {
    MoveSprintBacklogItemCommand command =
        MoveSprintBacklogItemCommand.builder()
            .sprintId(RequestIds.of(sprintId))
            .sprintBacklogItemId(RequestIds.of(sprintBacklogItemId))
            .targetStatus(request.getStatus())
            .actorEmployeeId(RequestIds.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = moveSprintBacklogItemCommandService.execute(command);
    SprintBacklogItem item = sprintBacklogItemQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(SprintBacklogItemResponse.from(item));
  }
}
