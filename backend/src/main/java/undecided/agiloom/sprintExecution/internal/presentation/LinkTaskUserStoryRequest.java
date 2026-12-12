package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** タスクと User Story の関連付けリクエスト（UC-SP-023）。ID は文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LinkTaskUserStoryRequest {

  /** 関連付ける User Story のID（必須）。 */
  @NotBlank private @Nullable String backlogItemId;

  /** 関連付ける従業員のID（必須）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
