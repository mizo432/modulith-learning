package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Persona解除リクエスト（UC-BL-023、INF-BL-19）。 */
@Data
class RemoveStoryMapPersonaRequest {
  @NotBlank private String personaId;
  @NotBlank private String actorEmployeeId;
}
