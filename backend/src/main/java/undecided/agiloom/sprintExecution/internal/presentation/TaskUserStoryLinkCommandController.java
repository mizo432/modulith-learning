package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.LinkTaskUserStoryCommand;
import undecided.agiloom.sprintExecution.internal.command.TaskUserStoryLinkCommandService;
import undecided.agiloom.sprintExecution.internal.command.UnlinkTaskUserStoryCommand;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Board（SCR-015）のタスクと User Story の関連のコマンド系API（UC-SP-023 タスクとUser Storyの関連を設定・解除する）。 */
@RestController
public class TaskUserStoryLinkCommandController {

  private final TaskUserStoryLinkCommandService taskUserStoryLinkCommandService;
  private final TaskQueryService taskQueryService;

  public TaskUserStoryLinkCommandController(
      TaskUserStoryLinkCommandService taskUserStoryLinkCommandService,
      TaskQueryService taskQueryService) {
    this.taskUserStoryLinkCommandService = taskUserStoryLinkCommandService;
    this.taskQueryService = taskQueryService;
  }

  /** タスクを User Story と関連付け（関連済みなら置き換え）、関連後のタスクを返す。 */
  @PutMapping("/api/v1/sprints/{sprintId}/tasks/{taskId}/user-story")
  public ResponseEntity<TaskUserStoryLinkResponse> linkUserStory(
      @PathVariable String sprintId,
      @PathVariable String taskId,
      @Valid @RequestBody LinkTaskUserStoryRequest request) {
    LinkTaskUserStoryCommand command =
        LinkTaskUserStoryCommand.builder()
            .sprintId(Ids.of(sprintId))
            .taskId(Ids.of(taskId))
            .backlogItemId(Ids.of(Objects.requireNonNull(request.getBacklogItemId())))
            .actorEmployeeId(Ids.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = taskUserStoryLinkCommandService.link(command);
    return ResponseEntity.ok(toResponse(id));
  }

  /** タスクと User Story の関連を解除し、解除後のタスクを返す。 */
  @DeleteMapping("/api/v1/sprints/{sprintId}/tasks/{taskId}/user-story")
  public ResponseEntity<TaskUserStoryLinkResponse> unlinkUserStory(
      @PathVariable String sprintId,
      @PathVariable String taskId,
      @Valid @RequestBody UnlinkTaskUserStoryRequest request) {
    UnlinkTaskUserStoryCommand command =
        UnlinkTaskUserStoryCommand.builder()
            .sprintId(Ids.of(sprintId))
            .taskId(Ids.of(taskId))
            .actorEmployeeId(Ids.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = taskUserStoryLinkCommandService.unlink(command);
    return ResponseEntity.ok(toResponse(id));
  }

  private TaskUserStoryLinkResponse toResponse(SnowflakeId id) {
    return TaskUserStoryLinkResponse.from(taskQueryService.findById(id).orElseThrow());
  }
}
