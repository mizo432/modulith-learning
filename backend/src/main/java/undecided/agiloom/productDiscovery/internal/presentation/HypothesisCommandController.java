package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommandService;
import undecided.agiloom.productDiscovery.internal.query.HypothesisQueryService;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説のコマンド系API（UC-DIS-010）。 */
@RestController
@RequestMapping("/api/v1/hypotheses")
public class HypothesisCommandController {

  private final CreateHypothesisCommandService createHypothesisCommandService;
  private final HypothesisQueryService hypothesisQueryService;
  private final HypothesisResponseConverter hypothesisResponseConverter;

  public HypothesisCommandController(
      CreateHypothesisCommandService createHypothesisCommandService,
      HypothesisQueryService hypothesisQueryService,
      HypothesisResponseConverter hypothesisResponseConverter) {
    this.createHypothesisCommandService = createHypothesisCommandService;
    this.hypothesisQueryService = hypothesisQueryService;
    this.hypothesisResponseConverter = hypothesisResponseConverter;
  }

  @PostMapping
  public ResponseEntity<HypothesisResponse> createHypothesis(
      @Valid @RequestBody CreateHypothesisRequest request) {
    CreateHypothesisCommand command =
        CreateHypothesisCommand.builder()
            .issueId(request.getIssueId())
            .title(request.getTitle())
            .hypothesisContent(request.getHypothesisContent())
            .verificationMethod(request.getVerificationMethod())
            .build();

    SnowflakeId id = createHypothesisCommandService.execute(command);
    Hypothesis hypothesis = hypothesisQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(hypothesisResponseConverter.toHypothesisResponse(hypothesis));
  }
}
