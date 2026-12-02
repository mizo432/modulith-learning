package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Task追加リクエスト（UC-BL-023 第1段）。 */
@Data
class AddStoryMapTaskRequest {
  @NotBlank private String name;
  private String description;
  private String expectedOutcome;
  private String painPoint;
  private String opportunity;
  @NotBlank private String actorEmployeeId;
}
