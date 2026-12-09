package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** Sprint Goalのレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SprintGoalResponse {
  private String id;
  private String sprintId;
  private String goalDescription;
  private @Nullable String relatedItems;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
