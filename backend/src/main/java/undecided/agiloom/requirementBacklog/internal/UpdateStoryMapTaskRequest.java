package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.jspecify.annotations.Nullable;

/** Story Map Task更新リクエスト（UC-BL-023 第1段）。activityIdが現在の所属と異なる場合は移動する。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class UpdateStoryMapTaskRequest {
  @NotBlank private String name;
  @Nullable private String description;
  @Nullable private String expectedOutcome;
  @Nullable private String painPoint;
  @Nullable private String opportunity;
  @NotBlank private String activityId;
  @NotBlank private String actorEmployeeId;
}
