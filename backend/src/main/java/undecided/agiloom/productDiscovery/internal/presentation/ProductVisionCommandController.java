package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductVisionQueryService;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Visionのコマンド系API（UC-DIS-001）。 */
@RestController
@RequestMapping("/api/v1/product-visions")
public class ProductVisionCommandController {

  private final CreateProductVisionCommandService createProductVisionCommandService;
  private final ProductVisionQueryService productVisionQueryService;
  private final ProductVisionResponseConverter productVisionResponseConverter;

  public ProductVisionCommandController(
      CreateProductVisionCommandService createProductVisionCommandService,
      ProductVisionQueryService productVisionQueryService,
      ProductVisionResponseConverter productVisionResponseConverter) {
    this.createProductVisionCommandService = createProductVisionCommandService;
    this.productVisionQueryService = productVisionQueryService;
    this.productVisionResponseConverter = productVisionResponseConverter;
  }

  @PostMapping
  public ResponseEntity<ProductVisionResponse> createProductVision(
      @Valid @RequestBody CreateProductVisionRequest request) {
    CreateProductVisionCommand command =
        CreateProductVisionCommand.builder()
            .targetUsers(request.getTargetUsers())
            .problem(request.getProblem())
            .futureVision(request.getFutureVision())
            .build();

    SnowflakeId id = createProductVisionCommandService.execute(command);
    ProductVision productVision = productVisionQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(productVisionResponseConverter.toProductVisionResponse(productVision));
  }
}
