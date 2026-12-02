package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map削除リクエスト（UC-BL-023 第1段）。 */
@Data
class DeleteStoryMapRequest {
  @NotBlank private String actorEmployeeId;
}
