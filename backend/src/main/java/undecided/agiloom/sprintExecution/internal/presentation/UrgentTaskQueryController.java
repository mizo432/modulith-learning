package undecided.agiloom.sprintExecution.internal.presentation;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.internal.query.UrgentTaskView;
import undecided.supporting.snowflake.SnowflakeId;

/** Urgentタスクの参照系API（UC-SP-022 Urgentタスクを参照する）。 */
@RestController
public class UrgentTaskQueryController {

  private final TaskQueryService taskQueryService;

  public UrgentTaskQueryController(TaskQueryService taskQueryService) {
    this.taskQueryService = taskQueryService;
  }

  /** スプリントの Urgent タスク一覧を、優先順位の昇順（未設定は最後）で返す。 */
  @GetMapping("/api/v1/sprints/{sprintId}/urgent-tasks")
  public ResponseEntity<List<UrgentTaskResponse>> listUrgentTasks(@PathVariable String sprintId) {
    List<UrgentTaskResponse> body =
        taskQueryService.findUrgentTasksBySprintId(Ids.of(sprintId)).stream()
            .map(UrgentTaskQueryController::toResponse)
            .toList();
    return ResponseEntity.ok(body);
  }

  /** Urgent タスクの詳細を返す。 */
  @GetMapping("/api/v1/sprints/{sprintId}/urgent-tasks/{taskId}")
  public ResponseEntity<UrgentTaskResponse> getUrgentTask(
      @PathVariable String sprintId, @PathVariable String taskId) {
    SnowflakeId sprint = Ids.of(sprintId);
    SnowflakeId task = Ids.of(taskId);
    return ResponseEntity.ok(toResponse(taskQueryService.getUrgentTask(sprint, task)));
  }

  private static UrgentTaskResponse toResponse(UrgentTaskView view) {
    return UrgentTaskResponse.from(view.task(), view.assignments());
  }
}
