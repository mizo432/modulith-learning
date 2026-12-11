package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Board（SCR-015）のUrgentタスク登録API（UC-SP-020 Urgentタスクを登録する）。 */
@RestController
public class UrgentTaskCommandController {

  private final RegisterUrgentTaskCommandService registerUrgentTaskCommandService;
  private final TaskQueryService taskQueryService;

  public UrgentTaskCommandController(
      RegisterUrgentTaskCommandService registerUrgentTaskCommandService,
      TaskQueryService taskQueryService) {
    this.registerUrgentTaskCommandService = registerUrgentTaskCommandService;
    this.taskQueryService = taskQueryService;
  }

  /** スプリントに Urgent タスクを直接登録し、登録したタスクを返す。 */
  @PostMapping("/api/v1/sprints/{sprintId}/urgent-tasks")
  public ResponseEntity<UrgentTaskResponse> registerUrgentTask(
      @PathVariable String sprintId, @Valid @RequestBody RegisterUrgentTaskRequest request) {
    RegisterUrgentTaskCommand command =
        RegisterUrgentTaskCommand.builder()
            .sprintId(Ids.of(sprintId))
            .title(request.getTitle())
            .description(request.getDescription())
            .actorEmployeeId(Ids.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = registerUrgentTaskCommandService.execute(command);
    Task task = taskQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(UrgentTaskResponse.from(task));
  }
}
