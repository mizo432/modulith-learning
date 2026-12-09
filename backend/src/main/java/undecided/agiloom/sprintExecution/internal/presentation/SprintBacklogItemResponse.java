package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.TaskStatus;

/** Sprint Backlog項目のレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SprintBacklogItemResponse {
  private String id;
  private String sprintId;
  private String backlogItemId;
  private @Nullable String workDescription;
  private TaskStatus status;
  private @Nullable String assigneeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
