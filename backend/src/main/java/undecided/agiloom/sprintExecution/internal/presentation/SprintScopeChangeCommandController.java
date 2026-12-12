package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.RecordSprintScopeChangeCommand;
import undecided.agiloom.sprintExecution.internal.command.RecordSprintScopeChangeCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintScopeChangeQueryService;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Board（SCR-015）の Sprint Scope Change のコマンド系API（UC-SP-024 Sprint Scope Changeを記録する）。 */
@RestController
public class SprintScopeChangeCommandController {

  private final RecordSprintScopeChangeCommandService recordSprintScopeChangeCommandService;
  private final SprintScopeChangeQueryService sprintScopeChangeQueryService;

  public SprintScopeChangeCommandController(
      RecordSprintScopeChangeCommandService recordSprintScopeChangeCommandService,
      SprintScopeChangeQueryService sprintScopeChangeQueryService) {
    this.recordSprintScopeChangeCommandService = recordSprintScopeChangeCommandService;
    this.sprintScopeChangeQueryService = sprintScopeChangeQueryService;
  }

  /** Urgent タスクの追加・削除による Sprint 範囲の変更を記録し、記録した内容を返す。 */
  @PostMapping("/api/v1/sprints/{sprintId}/scope-changes")
  public ResponseEntity<SprintScopeChangeResponse> recordScopeChange(
      @PathVariable String sprintId, @Valid @RequestBody RecordSprintScopeChangeRequest request) {
    RecordSprintScopeChangeCommand command =
        RecordSprintScopeChangeCommand.builder()
            .sprintId(Ids.of(sprintId))
            .taskId(Ids.of(Objects.requireNonNull(request.getTaskId())))
            .changeType(request.getChangeType())
            .reason(request.getReason())
            .actorEmployeeId(Ids.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = recordSprintScopeChangeCommandService.execute(command);
    return ResponseEntity.ok(
        SprintScopeChangeResponse.from(sprintScopeChangeQueryService.findById(id).orElseThrow()));
  }
}
