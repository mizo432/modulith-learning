package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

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

  /** Sprint Backlog項目エンティティから応答を作る。 */
  public static SprintBacklogItemResponse from(SprintBacklogItem item) {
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

  private static String text(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
