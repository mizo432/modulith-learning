package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** Story Map Story配置リクエスト（UC-BL-023 第1段）。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class PlaceStoryMapStoryRequest {
  @NotBlank private String backlogItemId;
  @NotBlank private String actorEmployeeId;
}
