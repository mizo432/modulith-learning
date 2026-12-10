package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** Sprint Review 開始リクエスト（UC-SR-001）。 */
@Data
@NoArgsConstructor
class StartSprintReviewRequest {

  /** 開始を操作する従業員の ID（必須。PO または SM であることを検証する、UC-SR-001 制約3）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
