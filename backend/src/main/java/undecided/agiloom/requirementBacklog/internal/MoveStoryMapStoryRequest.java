package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Story移動リクエスト（UC-BL-023 第1段）。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class MoveStoryMapStoryRequest {
  @NotBlank private String taskId;
  @NotBlank private String actorEmployeeId;
}
