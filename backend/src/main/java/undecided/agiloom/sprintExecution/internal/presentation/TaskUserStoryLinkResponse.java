package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * タスクと User Story の関連のレスポンス（UC-SP-023）。ID は JavaScript の Number 精度対策のため文字列で返す。関連がない場合の
 * backlogItemId は null。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskUserStoryLinkResponse {
  private String taskId;
  private String sprintId;
  private @Nullable String backlogItemId;
  private LocalDateTime updatedAt;

  /** タスクエンティティから応答を作る。 */
  public static TaskUserStoryLinkResponse from(Task task) {
    SnowflakeId backlogItemId = task.getBacklogItemId();
    return TaskUserStoryLinkResponse.builder()
        .taskId(text(task.getId()))
        .sprintId(text(task.getSprintId()))
        .backlogItemId(backlogItemId == null ? null : text(backlogItemId))
        .updatedAt(task.getUpdatedAt())
        .build();
  }

  private static String text(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
