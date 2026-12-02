package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Story配置リクエスト（UC-BL-023 第1段）。 */
@Data
class PlaceStoryMapStoryRequest {
  @NotBlank private String backlogItemId;
  @NotBlank private String actorEmployeeId;
}
