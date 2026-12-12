package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** Sprint Review 終了リクエスト（UC-SR-013）。 */
@Data
@NoArgsConstructor
class EndSprintReviewRequest {

  /** 終了を操作する従業員の ID（必須。PO または SM であることを検証する、UC-SR-013 制約1）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
