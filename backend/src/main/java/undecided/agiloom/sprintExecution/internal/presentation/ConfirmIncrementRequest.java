package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.IncrementConfirmed;

/** インクリメント完成確認リクエスト（UC-SP-015）。ID は JSON では文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmIncrementRequest {

  /** 完成の定義（DoD）を満たすと確認者が判定したか（必須。false の場合は完成確認できない）。 */
  @NotNull private @Nullable Boolean definitionOfDoneSatisfied;

  /** 確認時の備考（任意、EVT-SP-012 の confirmation_notes）。 */
  @Size(max = IncrementConfirmed.CONFIRMATION_NOTES_MAX_LENGTH)
  private @Nullable String confirmationNotes;

  /** 完成確認する従業員のID（必須、EVT-SP-012 の confirmed_by）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
