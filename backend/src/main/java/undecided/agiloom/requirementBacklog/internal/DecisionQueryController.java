package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.Decision;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class DecisionQueryController {

  private final DecisionQueryService decisionQueryService;
  private final DecisionResponseConverter decisionResponseConverter;

  DecisionQueryController(
      DecisionQueryService decisionQueryService,
      DecisionResponseConverter decisionResponseConverter) {
    this.decisionQueryService = decisionQueryService;
    this.decisionResponseConverter = decisionResponseConverter;
  }

  @GetMapping("/api/v1/decisions")
  @Transactional(readOnly = true)
  List<DecisionResponse> getDecisions(@RequestParam String scrumTeamId) {
    List<Decision> decisions = decisionQueryService.findByScrumTeamId(idOf(scrumTeamId));
    return decisions.stream().map(decisionResponseConverter::toDecisionResponse).toList();
  }

  @GetMapping("/api/v1/decisions/{id}")
  @Transactional(readOnly = true)
  DecisionResponse getDecision(@PathVariable String id) {
    SnowflakeId decisionId = idOf(id);
    Decision decision =
        decisionQueryService
            .findById(decisionId)
            .orElseThrow(() -> new IllegalArgumentException("Decision not found: " + decisionId));
    return decisionResponseConverter.toDecisionResponse(decision);
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
