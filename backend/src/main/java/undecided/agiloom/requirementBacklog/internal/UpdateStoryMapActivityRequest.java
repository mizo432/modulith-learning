package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.jspecify.annotations.Nullable;

/** Story Map Activity更新リクエスト（UC-BL-023 第1段）。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class UpdateStoryMapActivityRequest {
  @NotBlank private String name;
  @Nullable private String description;
  @Nullable private String personaId;
  @NotBlank private String actorEmployeeId;
}
