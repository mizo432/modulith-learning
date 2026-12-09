package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommandService;
import undecided.agiloom.productDiscovery.internal.query.KanoEvaluationQueryService;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価のコマンド系API（UC-DIS-022）。 */
@RestController
@RequestMapping("/api/v1/kano-evaluations")
public class KanoEvaluationCommandController {

  private final CreateKanoQuestionnaireCommandService createKanoQuestionnaireCommandService;
  private final KanoEvaluationQueryService kanoEvaluationQueryService;
  private final KanoEvaluationResponseConverter kanoEvaluationResponseConverter;

  public KanoEvaluationCommandController(
      CreateKanoQuestionnaireCommandService createKanoQuestionnaireCommandService,
      KanoEvaluationQueryService kanoEvaluationQueryService,
      KanoEvaluationResponseConverter kanoEvaluationResponseConverter) {
    this.createKanoQuestionnaireCommandService = createKanoQuestionnaireCommandService;
    this.kanoEvaluationQueryService = kanoEvaluationQueryService;
    this.kanoEvaluationResponseConverter = kanoEvaluationResponseConverter;
  }

  @PostMapping
  public ResponseEntity<KanoEvaluationResponse> createKanoQuestionnaire(
      @Valid @RequestBody CreateKanoQuestionnaireRequest request) {
    CreateKanoQuestionnaireCommand command =
        CreateKanoQuestionnaireCommand.builder()
            .requestId(request.getRequestId())
            .questionId(request.getQuestionId())
            .functionalQuestion(request.getFunctionalQuestion())
            .nonFunctionalQuestion(request.getNonFunctionalQuestion())
            .build();

    SnowflakeId id = createKanoQuestionnaireCommandService.execute(command);
    KanoEvaluation created = kanoEvaluationQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(kanoEvaluationResponseConverter.toKanoEvaluationResponse(created));
  }
}
