package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Activity更新リクエスト（UC-BL-023 第1段）。 */
@Data
class UpdateStoryMapActivityRequest {
  @NotBlank private String name;
  private String description;
  private String personaId;
  @NotBlank private String actorEmployeeId;
}
