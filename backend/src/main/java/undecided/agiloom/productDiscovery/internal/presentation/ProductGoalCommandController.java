package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductGoalCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductGoalQueryService;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goalのコマンド系API（UC-DIS-004）。 */
@RestController
@RequestMapping("/api/v1/product-goals")
public class ProductGoalCommandController {

  private final CreateProductGoalCommandService createProductGoalCommandService;
  private final ProductGoalQueryService productGoalQueryService;
  private final ProductGoalResponseConverter productGoalResponseConverter;

  public ProductGoalCommandController(
      CreateProductGoalCommandService createProductGoalCommandService,
      ProductGoalQueryService productGoalQueryService,
      ProductGoalResponseConverter productGoalResponseConverter) {
    this.createProductGoalCommandService = createProductGoalCommandService;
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
}
