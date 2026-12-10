package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;

/** ExperimentPlanエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class ExperimentPlanResponseConverter {

  public ExperimentPlanResponse toExperimentPlanResponse(ExperimentPlan experimentPlan) {
    return ExperimentPlanResponse.builder()
        .id(experimentPlan.getId())
        .hypothesisId(experimentPlan.getHypothesisId())
        .title(experimentPlan.getTitle())
        .planContent(experimentPlan.getPlanContent())
        .result(experimentPlan.getResult())
        .learning(experimentPlan.getLearning())
        .status(experimentPlan.getStatus())
        .createdAt(experimentPlan.getCreatedAt())
        .updatedAt(experimentPlan.getUpdatedAt())
        .build();
  }
}
