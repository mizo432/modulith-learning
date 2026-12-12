package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** タスクと User Story の関連解除リクエスト（UC-SP-023）。ID は文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UnlinkTaskUserStoryRequest {

  /** 関連を解除する従業員のID（必須）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
