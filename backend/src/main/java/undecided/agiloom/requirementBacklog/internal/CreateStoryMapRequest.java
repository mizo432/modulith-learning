package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.jspecify.annotations.Nullable;

/** Story Map作成リクエスト（UC-BL-023 第1段）。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class CreateStoryMapRequest {
  @NotBlank private String scrumTeamId;
  @NotBlank private String productId;
  @NotBlank private String mapName;
  @Nullable private String description;
  @NotBlank private String actorEmployeeId;
}
