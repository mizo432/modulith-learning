package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.TaskStatus;

/** ボード更新（Sprint Backlog項目の状態移動）リクエスト（UC-SP-008）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MoveSprintBacklogItemRequest {

  /** 移動先の状態（必須）。 */
  @NotNull private @Nullable TaskStatus status;

  /** ボードを更新する従業員のID（必須、EVT-SP-007 の updated_by）。JSON では文字列で受け取る。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
