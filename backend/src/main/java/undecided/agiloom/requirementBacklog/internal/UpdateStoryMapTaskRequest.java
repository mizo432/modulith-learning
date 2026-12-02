package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Task更新リクエスト（UC-BL-023 第1段）。activityIdが現在の所属と異なる場合は移動する。 */
@Data
class UpdateStoryMapTaskRequest {
  @NotBlank private String name;
  private String description;
  private String expectedOutcome;
  private String painPoint;
  private String opportunity;
  @NotBlank private String activityId;
  @NotBlank private String actorEmployeeId;
}
