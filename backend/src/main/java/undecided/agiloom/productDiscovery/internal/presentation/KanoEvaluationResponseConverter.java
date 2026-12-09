package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;

/** KanoEvaluationエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class KanoEvaluationResponseConverter {

  public KanoEvaluationResponse toKanoEvaluationResponse(KanoEvaluation kanoEvaluation) {
    return KanoEvaluationResponse.builder()
        .id(kanoEvaluation.getId())
        .requestId(kanoEvaluation.getRequestId())
        .questionId(kanoEvaluation.getQuestionId())
        .functionalQuestion(kanoEvaluation.getFunctionalQuestion())
        .nonFunctionalQuestion(kanoEvaluation.getNonFunctionalQuestion())
        .responseCount(kanoEvaluation.getResponseCount())
        .classification(kanoEvaluation.getClassification())
        .createdAt(kanoEvaluation.getCreatedAt())
        .updatedAt(kanoEvaluation.getUpdatedAt())
        .build();
  }
}
