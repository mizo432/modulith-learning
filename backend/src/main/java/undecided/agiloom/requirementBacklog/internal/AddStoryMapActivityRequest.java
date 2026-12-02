package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Activity追加リクエスト（UC-BL-023 第1段）。 */
@Data
class AddStoryMapActivityRequest {
  @NotBlank private String name;
  private String description;
  private String personaId;
  @NotBlank private String actorEmployeeId;
}
