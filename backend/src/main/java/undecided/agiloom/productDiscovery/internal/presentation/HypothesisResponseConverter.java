package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.Hypothesis;

/** HypothesisエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class HypothesisResponseConverter {

  public HypothesisResponse toHypothesisResponse(Hypothesis hypothesis) {
    return HypothesisResponse.builder()
        .id(hypothesis.getId())
        .issueId(hypothesis.getIssueId())
        .title(hypothesis.getTitle())
        .hypothesisContent(hypothesis.getHypothesisContent())
        .verificationMethod(hypothesis.getVerificationMethod())
        .status(hypothesis.getStatus())
        .createdAt(hypothesis.getCreatedAt())
        .updatedAt(hypothesis.getUpdatedAt())
        .build();
  }
}
