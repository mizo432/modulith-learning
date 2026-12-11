package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.command.UpdateUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Board（SCR-015）のUrgentタスクのコマンド系API（UC-SP-020 Urgentタスクを登録する、UC-SP-021 Urgentタスクを更新する）。
 */
@RestController
public class UrgentTaskCommandController {

  private final RegisterUrgentTaskCommandService registerUrgentTaskCommandService;
  private final UpdateUrgentTaskCommandService updateUrgentTaskCommandService;
  private final TaskQueryService taskQueryService;

  public UrgentTaskCommandController(
      RegisterUrgentTaskCommandService registerUrgentTaskCommandService,
      UpdateUrgentTaskCommandService updateUrgentTaskCommandService,
      TaskQueryService taskQueryService) {
    this.registerUrgentTaskCommandService = registerUrgentTaskCommandService;
    this.updateUrgentTaskCommandService = updateUrgentTaskCommandService;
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
    return ResponseEntity.ok(toResponse(id));
  }

  /** Urgent タスクの進捗（状態）・担当者・優先順位を更新し、更新後のタスクを返す。 */
  @PutMapping("/api/v1/sprints/{sprintId}/urgent-tasks/{taskId}")
  public ResponseEntity<UrgentTaskResponse> updateUrgentTask(
      @PathVariable String sprintId,
      @PathVariable String taskId,
      @Valid @RequestBody UpdateUrgentTaskRequest request) {
    List<String> assigneeIds = request.getAssigneeIds();
    UpdateUrgentTaskCommand command =
        UpdateUrgentTaskCommand.builder()
            .sprintId(Ids.of(sprintId))
            .taskId(Ids.of(taskId))
            .status(request.getStatus())
            .assigneeIds(assigneeIds == null ? null : assigneeIds.stream().map(Ids::of).toList())
            .priority(request.getPriority())
            .actorEmployeeId(Ids.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = updateUrgentTaskCommandService.execute(command);
    return ResponseEntity.ok(toResponse(id));
  }

  private UrgentTaskResponse toResponse(SnowflakeId id) {
    Task task = taskQueryService.findById(id).orElseThrow();
    return UrgentTaskResponse.from(task, taskQueryService.findAssignments(id));
  }
}
