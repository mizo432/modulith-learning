package undecided.agiloom.requirementBacklog.internal;

import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.Decision;

/**
 * 意思決定エンティティを DecisionResponse DTO に変換するコンバーターです。
 */
@Component
class DecisionResponseConverter {

  DecisionResponse toDecisionResponse(Decision decision) {
    return DecisionResponse.builder()
        .id(decision.getId())
        .scrumTeamId(String.valueOf(decision.getScrumTeamId().value()))
        .content(decision.getContent())
        .rationale(decision.getRationale())
        .deciderEmployeeId(String.valueOf(decision.getDeciderEmployeeId().value()))
        .impactScope(decision.getImpactScope())
        .recorderEmployeeId(String.valueOf(decision.getRecorderEmployeeId().value()))
        .createdAt(decision.getCreatedAt())
        .updatedAt(decision.getUpdatedAt())
        .build();
  }
}
