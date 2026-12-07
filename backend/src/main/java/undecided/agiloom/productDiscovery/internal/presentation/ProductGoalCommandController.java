package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductGoalQueryService;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goalのコマンド系API（UC-DIS-004・UC-DIS-005）。 */
@RestController
@RequestMapping("/api/v1/product-goals")
public class ProductGoalCommandController {

  private final CreateProductGoalCommandService createProductGoalCommandService;
  private final UpdateProductGoalCommandService updateProductGoalCommandService;
  private final ProductGoalQueryService productGoalQueryService;
  private final ProductGoalResponseConverter productGoalResponseConverter;

  public ProductGoalCommandController(
      CreateProductGoalCommandService createProductGoalCommandService,
      UpdateProductGoalCommandService updateProductGoalCommandService,
      ProductGoalQueryService productGoalQueryService,
      ProductGoalResponseConverter productGoalResponseConverter) {
    this.createProductGoalCommandService = createProductGoalCommandService;
    this.updateProductGoalCommandService = updateProductGoalCommandService;
    this.productGoalQueryService = productGoalQueryService;
    this.productGoalResponseConverter = productGoalResponseConverter;
  }

  @PostMapping
  public ResponseEntity<ProductGoalResponse> createProductGoal(
      @Valid @RequestBody CreateProductGoalRequest request) {
    CreateProductGoalCommand command =
        CreateProductGoalCommand.builder()
            .productVisionId(request.getProductVisionId())
            .title(request.getTitle())
            .description(request.getDescription())
            .startDate(request.getStartDate())
            .endDate(request.getEndDate())
            .build();

    SnowflakeId id = createProductGoalCommandService.execute(command);
    ProductGoal productGoal = productGoalQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(productGoalResponseConverter.toProductGoalResponse(productGoal));
  }

  @PutMapping("/{productGoalId}")
  public ResponseEntity<ProductGoalResponse> updateProductGoal(
      @PathVariable String productGoalId, @Valid @RequestBody UpdateProductGoalRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、ProductCommandController と同じく文字列で受けて変換する
    UpdateProductGoalCommand command =
        UpdateProductGoalCommand.builder()
            .productGoalId(SnowflakeId.of(Long.parseLong(productGoalId)))
            .title(request.getTitle())
            .description(request.getDescription())
            .startDate(request.getStartDate())
            .endDate(request.getEndDate())
            .status(request.getStatus())
            .build();

    SnowflakeId id = updateProductGoalCommandService.execute(command);
    ProductGoal productGoal = productGoalQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(productGoalResponseConverter.toProductGoalResponse(productGoal));
  }
}
