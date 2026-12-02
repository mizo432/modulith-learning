package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map作成リクエスト（UC-BL-023 第1段）。 */
@Data
class CreateStoryMapRequest {
  @NotBlank private String scrumTeamId;
  @NotBlank private String productId;
  @NotBlank private String mapName;
  private String description;
  @NotBlank private String actorEmployeeId;
}
