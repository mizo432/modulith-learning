package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.agiloom.sprintExecution.spi.TaskType;

/** Urgentタスクのレスポンス（UC-SP-020）。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UrgentTaskResponse {
  private String id;
  private String sprintId;
  private String title;
  private @Nullable String description;
  private TaskType taskType;
  private TaskStatus status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  /** タスクエンティティから応答を作る。 */
  public static UrgentTaskResponse from(Task task) {
    return UrgentTaskResponse.builder()
        .id(Objects.requireNonNull(task.getId().value()).toString())
        .sprintId(Objects.requireNonNull(task.getSprintId().value()).toString())
        .title(task.getTitle())
        .description(task.getDescription())
        .taskType(task.getTaskType())
        .status(task.getStatus())
        .createdAt(task.getCreatedAt())
        .updatedAt(task.getUpdatedAt())
        .build();
  }
}
