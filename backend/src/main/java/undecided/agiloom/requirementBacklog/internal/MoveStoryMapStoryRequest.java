package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Story移動リクエスト（UC-BL-023 第1段）。 */
@Data
class MoveStoryMapStoryRequest {
  @NotBlank private String taskId;
  @NotBlank private String actorEmployeeId;
}
