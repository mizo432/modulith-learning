package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Task;

/** Urgentタスク登録リクエスト（UC-SP-020）。ID は JSON では文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterUrgentTaskRequest {

  /** タスクのタイトル（必須）。 */
  @NotBlank
  @Size(max = Task.TITLE_MAX_LENGTH)
  private @Nullable String title;

  /** タスクの説明（任意）。 */
  @Size(max = Task.DESCRIPTION_MAX_LENGTH)
  private @Nullable String description;

  /** タスクを登録する従業員のID（必須）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
