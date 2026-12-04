package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

/** Story Map並べ替えリクエスト（UC-BL-023 第1段）。orderedIdsを表示順に並べる。 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class StoryMapReorderRequest {
  @NotNull private List<String> orderedIds;
  @NotBlank private String actorEmployeeId;
}
