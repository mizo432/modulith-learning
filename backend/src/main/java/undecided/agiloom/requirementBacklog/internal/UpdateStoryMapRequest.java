package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map更新リクエスト（UC-BL-023 第1段）。 */
@Data
class UpdateStoryMapRequest {
  @NotBlank private String mapName;
  private String description;
  @NotBlank private String status;
  @NotBlank private String actorEmployeeId;
}
