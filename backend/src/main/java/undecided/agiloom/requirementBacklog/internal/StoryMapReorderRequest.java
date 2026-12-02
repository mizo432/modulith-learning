package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

/** Story Map並べ替えリクエスト（UC-BL-023 第1段）。orderedIdsを表示順に並べる。 */
@Data
class StoryMapReorderRequest {
  @NotNull private List<String> orderedIds;
  @NotBlank private String actorEmployeeId;
}
