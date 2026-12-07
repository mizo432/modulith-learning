package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateProductVisionCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductVisionCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateProductVisionCommandService;
import undecided.agiloom.productDiscovery.internal.query.ProductVisionQueryService;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Visionのコマンド系API（UC-DIS-001・UC-DIS-002）。 */
@RestController
@RequestMapping("/api/v1/product-visions")
public class ProductVisionCommandController {

  private final CreateProductVisionCommandService createProductVisionCommandService;
  private final UpdateProductVisionCommandService updateProductVisionCommandService;
  private final ProductVisionQueryService productVisionQueryService;
  private final ProductVisionResponseConverter productVisionResponseConverter;

  public ProductVisionCommandController(
      CreateProductVisionCommandService createProductVisionCommandService,
      UpdateProductVisionCommandService updateProductVisionCommandService,
      ProductVisionQueryService productVisionQueryService,
      ProductVisionResponseConverter productVisionResponseConverter) {
    this.createProductVisionCommandService = createProductVisionCommandService;
    this.updateProductVisionCommandService = updateProductVisionCommandService;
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

  @PutMapping("/{productVisionId}")
  public ResponseEntity<ProductVisionResponse> updateProductVision(
      @PathVariable SnowflakeId productVisionId, @Valid @RequestBody UpdateProductVisionRequest request) {
    UpdateProductVisionCommand command =
        UpdateProductVisionCommand.builder()
            .productVisionId(productVisionId)
            .targetUsers(request.getTargetUsers())
            .problem(request.getProblem())
            .futureVision(request.getFutureVision())
            .build();

    SnowflakeId id = updateProductVisionCommandService.execute(command);
    ProductVision productVision = productVisionQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(productVisionResponseConverter.toProductVisionResponse(productVision));
  }
}
