package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.Decision;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class DecisionCommandController {

  private final RecordDecisionCommandService recordDecisionCommandService;
  private final DecisionQueryService decisionQueryService;
  private final DecisionResponseConverter decisionResponseConverter;

  DecisionCommandController(
      RecordDecisionCommandService recordDecisionCommandService,
      DecisionQueryService decisionQueryService,
      DecisionResponseConverter decisionResponseConverter) {
    this.recordDecisionCommandService = recordDecisionCommandService;
    this.decisionQueryService = decisionQueryService;
    this.decisionResponseConverter = decisionResponseConverter;
  }

  @PostMapping("/api/v1/decisions")
  ResponseEntity<DecisionResponse> recordDecision(
      @Valid @RequestBody RecordDecisionRequest request) {
    RecordDecisionCommand command =
        RecordDecisionCommand.builder()
            .scrumTeamId(idOf(request.getScrumTeamId()))
            .content(request.getContent())
            .rationale(request.getRationale())
            .deciderEmployeeId(idOf(request.getDeciderEmployeeId()))
            .impactScope(request.getImpactScope())
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build();

    SnowflakeId id = recordDecisionCommandService.execute(command);
    Decision decision = decisionQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(201)
        .body(decisionResponseConverter.toDecisionResponse(decision));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
