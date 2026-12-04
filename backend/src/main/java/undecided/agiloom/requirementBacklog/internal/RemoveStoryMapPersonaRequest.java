package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Persona解除リクエスト（UC-BL-023、INF-BL-19）。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class RemoveStoryMapPersonaRequest {
  @NotBlank private String personaId;
  @NotBlank private String actorEmployeeId;
}
