package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** ES-03 から取得した関連付け候補の一覧（UC-BL-025、Issue #1131）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class SourceControlCandidatesResponse {
  private List<SourceControlCandidateResponse> candidates;
}
