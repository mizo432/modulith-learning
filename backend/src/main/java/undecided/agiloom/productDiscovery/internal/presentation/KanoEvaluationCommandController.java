package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.ConductKanoEvaluationCommand;
import undecided.agiloom.productDiscovery.internal.command.ConductKanoEvaluationCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommandService;
import undecided.agiloom.productDiscovery.internal.query.KanoEvaluationQueryService;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoResponse;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価のコマンド系API（UC-DIS-022 質問票の作成、UC-DIS-023 評価の実施）。 */
@RestController
@RequestMapping("/api/v1/kano-evaluations")
public class KanoEvaluationCommandController {

  private final CreateKanoQuestionnaireCommandService createKanoQuestionnaireCommandService;
  private final ConductKanoEvaluationCommandService conductKanoEvaluationCommandService;
  private final KanoEvaluationQueryService kanoEvaluationQueryService;
  private final KanoEvaluationResponseConverter kanoEvaluationResponseConverter;

  public KanoEvaluationCommandController(
      CreateKanoQuestionnaireCommandService createKanoQuestionnaireCommandService,
      ConductKanoEvaluationCommandService conductKanoEvaluationCommandService,
      KanoEvaluationQueryService kanoEvaluationQueryService,
      KanoEvaluationResponseConverter kanoEvaluationResponseConverter) {
    this.createKanoQuestionnaireCommandService = createKanoQuestionnaireCommandService;
    this.conductKanoEvaluationCommandService = conductKanoEvaluationCommandService;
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

  @PostMapping("/{kanoEvaluationId}/evaluate")
  public ResponseEntity<KanoEvaluationResponse> conductKanoEvaluation(
      @PathVariable String kanoEvaluationId,
      @Valid @RequestBody ConductKanoEvaluationRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（HypothesisCommandController と同じ）
    ConductKanoEvaluationCommand command =
        ConductKanoEvaluationCommand.builder()
            .kanoEvaluationId(SnowflakeId.of(Long.parseLong(kanoEvaluationId)))
            .responses(
                request.getResponses().stream()
                    .map(r -> new KanoResponse(r.getFunctionalAnswer(), r.getNonFunctionalAnswer()))
                    .toList())
            .build();

    SnowflakeId id = conductKanoEvaluationCommandService.execute(command);
    KanoEvaluation evaluated = kanoEvaluationQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(kanoEvaluationResponseConverter.toKanoEvaluationResponse(evaluated));
  }
}
