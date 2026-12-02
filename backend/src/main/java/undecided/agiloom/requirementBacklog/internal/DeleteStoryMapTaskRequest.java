package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Task削除リクエスト（UC-BL-023 第1段）。 */
@Data
class DeleteStoryMapTaskRequest {
  @NotBlank private String actorEmployeeId;
}
