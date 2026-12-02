package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Activity削除リクエスト（UC-BL-023 第1段）。 */
@Data
class DeleteStoryMapActivityRequest {
  @NotBlank private String actorEmployeeId;
}
