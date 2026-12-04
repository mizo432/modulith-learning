package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.jspecify.annotations.Nullable;

/** Release SliceへのStory割り当てリクエスト（UC-BL-023 第2段）。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class AssignReleaseSliceStoryRequest {
  @NotBlank private String backlogItemId;
  @NotBlank private String actorEmployeeId;
}
