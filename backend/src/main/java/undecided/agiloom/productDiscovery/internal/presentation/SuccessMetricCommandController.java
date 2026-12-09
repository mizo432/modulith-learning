package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.RegisterSuccessMetricCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterSuccessMetricCommandService;
import undecided.agiloom.productDiscovery.internal.query.SuccessMetricQueryService;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標のコマンド系API（UC-DIS-020 登録）。 */
@RestController
@RequestMapping("/api/v1/success-metrics")
public class SuccessMetricCommandController {

  private final RegisterSuccessMetricCommandService registerSuccessMetricCommandService;
  private final SuccessMetricQueryService successMetricQueryService;
  private final SuccessMetricResponseConverter successMetricResponseConverter;

  public SuccessMetricCommandController(
      RegisterSuccessMetricCommandService registerSuccessMetricCommandService,
      SuccessMetricQueryService successMetricQueryService,
      SuccessMetricResponseConverter successMetricResponseConverter) {
    this.registerSuccessMetricCommandService = registerSuccessMetricCommandService;
    this.successMetricQueryService = successMetricQueryService;
    this.successMetricResponseConverter = successMetricResponseConverter;
  }

  @PostMapping
  public ResponseEntity<SuccessMetricResponse> registerSuccessMetric(
      @Valid @RequestBody RegisterSuccessMetricRequest request) {
    RegisterSuccessMetricCommand command =
        RegisterSuccessMetricCommand.builder()
            .productGoalId(request.getProductGoalId())
            .name(request.getName())
            .definition(request.getDefinition())
            .unit(request.getUnit())
            .baseline(request.getBaseline())
            .targetValue(request.getTargetValue())
            .dataSource(request.getDataSource())
            .updateFrequency(request.getUpdateFrequency())
            .build();

    SnowflakeId id = registerSuccessMetricCommandService.execute(command);
    SuccessMetric registered = successMetricQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(successMetricResponseConverter.toSuccessMetricResponse(registered));
  }
}
