package undecided.agiloom.requirementBacklog.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;

/** ES-03 から取得した関連付け候補1件の表示情報（UC-BL-025、Issue #1131）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class SourceControlCandidateResponse {
  private SourceControlLinkType linkType;
  private String linkTypeLabel;
  private String identifier;
  @Nullable private String title;
  @Nullable private String url;

  static SourceControlCandidateResponse from(SourceControlCandidate candidate) {
    return SourceControlCandidateResponse.builder()
        .linkType(candidate.linkType())
        .linkTypeLabel(candidate.linkType().label())
        .identifier(candidate.identifier())
        .title(candidate.title())
        .url(candidate.url())
        .build();
  }
}
