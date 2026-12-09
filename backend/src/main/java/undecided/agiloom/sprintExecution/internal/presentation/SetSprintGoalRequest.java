package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.SprintGoal;

/** Sprint Goal設定リクエスト（UC-SP-004）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SetSprintGoalRequest {

  /** スプリントの目的（必須、UC-SP-004 制約1・2）。 */
  @NotBlank
  @Size(max = SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH)
  private @Nullable String goalDescription;

  /** 関連項目（任意）。 */
  @Size(max = SprintGoal.RELATED_ITEMS_MAX_LENGTH)
  private @Nullable String relatedItems;
}
