package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.RegisterSuccessMetricCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterSuccessMetricCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateSuccessMetricCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateSuccessMetricCommandService;
import undecided.agiloom.productDiscovery.internal.query.SuccessMetricQueryService;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標のコマンド系API（UC-DIS-020 登録、UC-DIS-021 更新）。 */
@RestController
@RequestMapping("/api/v1/success-metrics")
public class SuccessMetricCommandController {

  private final RegisterSuccessMetricCommandService registerSuccessMetricCommandService;
  private final UpdateSuccessMetricCommandService updateSuccessMetricCommandService;
  private final SuccessMetricQueryService successMetricQueryService;
  private final SuccessMetricResponseConverter successMetricResponseConverter;

  public SuccessMetricCommandController(
      RegisterSuccessMetricCommandService registerSuccessMetricCommandService,
      UpdateSuccessMetricCommandService updateSuccessMetricCommandService,
      SuccessMetricQueryService successMetricQueryService,
      SuccessMetricResponseConverter successMetricResponseConverter) {
    this.registerSuccessMetricCommandService = registerSuccessMetricCommandService;
    this.updateSuccessMetricCommandService = updateSuccessMetricCommandService;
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

  @PutMapping("/{successMetricId}")
  public ResponseEntity<SuccessMetricResponse> updateSuccessMetric(
      @PathVariable String successMetricId,
      @Valid @RequestBody UpdateSuccessMetricRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（StakeholderCommandController と同じ）
    UpdateSuccessMetricCommand command =
        UpdateSuccessMetricCommand.builder()
            .successMetricId(SnowflakeId.of(Long.parseLong(successMetricId)))
            .name(request.getName())
            .definition(request.getDefinition())
            .unit(request.getUnit())
            .baseline(request.getBaseline())
            .targetValue(request.getTargetValue())
            .dataSource(request.getDataSource())
            .updateFrequency(request.getUpdateFrequency())
            .build();

    SnowflakeId id = updateSuccessMetricCommandService.execute(command);
    SuccessMetric updated = successMetricQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(successMetricResponseConverter.toSuccessMetricResponse(updated));
  }
}
