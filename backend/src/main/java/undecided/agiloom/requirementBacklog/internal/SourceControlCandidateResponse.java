package undecided.agiloom.requirementBacklog.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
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
  private String title;
  private String url;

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
