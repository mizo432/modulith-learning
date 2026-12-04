package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.jspecify.annotations.Nullable;

/** Story Map更新リクエスト（UC-BL-023 第1段）。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class UpdateStoryMapRequest {
  @NotBlank private String mapName;
  @Nullable private String description;
  @NotBlank private String status;
  @NotBlank private String actorEmployeeId;
}
