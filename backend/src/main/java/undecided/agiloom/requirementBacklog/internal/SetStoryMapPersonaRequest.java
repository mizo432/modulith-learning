package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Persona設定リクエスト（UC-BL-023、INF-BL-19）。 */
@Data
class SetStoryMapPersonaRequest {
  @NotBlank private String personaId;
  @NotBlank private String actorEmployeeId;
}
