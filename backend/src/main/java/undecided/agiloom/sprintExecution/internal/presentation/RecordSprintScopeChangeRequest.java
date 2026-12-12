package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.ScopeChangeType;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;

/** Sprint Scope Change 記録リクエスト（UC-SP-024）。ID は JSON では文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordSprintScopeChangeRequest {

  /** 対象 Urgent タスクのID（必須）。 */
  @NotBlank private @Nullable String taskId;

  /** 変更種別（必須）。 */
  @NotNull private @Nullable ScopeChangeType changeType;

  /** 理由（任意）。 */
  @Size(max = SprintScopeChange.REASON_MAX_LENGTH)
  private @Nullable String reason;

  /** 記録する従業員のID（必須）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
