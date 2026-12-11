package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskStatus;

/**
 * Urgentタスク更新リクエスト（UC-SP-021）。全項目更新のため、担当者・優先順位を省略すると担当者なし・優先順位なしにする。
 * ID は文字列で受け取る。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUrgentTaskRequest {

  /** 進捗（状態、必須）。 */
  @NotNull private @Nullable TaskStatus status;

  /** 担当者（従業員）のID（任意、複数可）。 */
  private @Nullable List<String> assigneeIds;

  /** 優先順位（任意）。数値が小さいほど優先度が高い。 */
  @Min(Task.PRIORITY_MIN)
  private @Nullable Integer priority;

  /** タスクを更新する従業員のID（必須）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
