package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreateExperimentPlanCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateExperimentPlanCommandService;
import undecided.agiloom.productDiscovery.internal.query.ExperimentPlanQueryService;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験計画のコマンド系API（UC-DIS-025 作成）。 */
@RestController
@RequestMapping("/api/v1/experiment-plans")
public class ExperimentPlanCommandController {

  private final CreateExperimentPlanCommandService createExperimentPlanCommandService;
  private final ExperimentPlanQueryService experimentPlanQueryService;
  private final ExperimentPlanResponseConverter experimentPlanResponseConverter;

  public ExperimentPlanCommandController(
      CreateExperimentPlanCommandService createExperimentPlanCommandService,
      ExperimentPlanQueryService experimentPlanQueryService,
      ExperimentPlanResponseConverter experimentPlanResponseConverter) {
    this.createExperimentPlanCommandService = createExperimentPlanCommandService;
    this.experimentPlanQueryService = experimentPlanQueryService;
    this.experimentPlanResponseConverter = experimentPlanResponseConverter;
  }

  @PostMapping
  public ResponseEntity<ExperimentPlanResponse> createExperimentPlan(
      @Valid @RequestBody CreateExperimentPlanRequest request) {
    CreateExperimentPlanCommand command =
        CreateExperimentPlanCommand.builder()
            .hypothesisId(request.getHypothesisId())
            .title(request.getTitle())
            .planContent(request.getPlanContent())
            .build();

    SnowflakeId id = createExperimentPlanCommandService.execute(command);
    ExperimentPlan experimentPlan = experimentPlanQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(
        experimentPlanResponseConverter.toExperimentPlanResponse(experimentPlan));
  }
}
