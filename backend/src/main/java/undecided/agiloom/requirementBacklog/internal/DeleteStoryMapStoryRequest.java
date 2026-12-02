package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Story配置削除リクエスト（UC-BL-023 第1段）。 */
@Data
class DeleteStoryMapStoryRequest {
  @NotBlank private String actorEmployeeId;
}
