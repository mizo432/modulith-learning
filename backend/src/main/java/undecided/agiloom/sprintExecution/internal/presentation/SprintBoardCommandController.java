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
    // String→SnowflakeId の変換器は登録されていないため、既存のスプリント API と同じく文字列で受けて変換する
    MoveSprintBacklogItemCommand command =
        MoveSprintBacklogItemCommand.builder()
            .sprintId(idOf(sprintId))
            .sprintBacklogItemId(idOf(sprintBacklogItemId))
            .targetStatus(request.getStatus())
            .actorEmployeeId(idOf(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = moveSprintBacklogItemCommandService.execute(command);
    SprintBacklogItem item = sprintBacklogItemQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(toResponse(item));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }

  private static String text(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }

  private SprintBacklogItemResponse toResponse(SprintBacklogItem item) {
    SnowflakeId assigneeId = item.getAssigneeId();
    return SprintBacklogItemResponse.builder()
        .id(text(item.getId()))
        .sprintId(text(item.getSprintId()))
        .backlogItemId(text(item.getBacklogItemId()))
        .workDescription(item.getWorkDescription())
        .status(item.getStatus())
        .assigneeId(assigneeId == null ? null : text(assigneeId))
        .createdAt(item.getCreatedAt())
        .updatedAt(item.getUpdatedAt())
        .build();
  }
}
