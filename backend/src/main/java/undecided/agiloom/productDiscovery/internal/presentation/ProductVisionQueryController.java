package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.query.ProductVisionQueryService;
import undecided.agiloom.productDiscovery.spi.ProductVision;

/** Product Visionの参照系API（UC-DIS-003）。 */
@RestController
@RequestMapping("/api/v1/product-visions")
public class ProductVisionQueryController {

  private final ProductVisionQueryService productVisionQueryService;
  private final ProductVisionResponseConverter productVisionResponseConverter;

  public ProductVisionQueryController(
      ProductVisionQueryService productVisionQueryService,
      ProductVisionResponseConverter productVisionResponseConverter) {
    this.productVisionQueryService = productVisionQueryService;
    this.productVisionResponseConverter = productVisionResponseConverter;
  }

  @GetMapping
  @Transactional(readOnly = true)
  public ResponseEntity<ProductVisionResponse> getCurrentProductVision() {
    ProductVision productVision =
        productVisionQueryService
            .findCurrent()
            .orElseThrow(() -> new EntityNotFoundException("Product Vision not found"));
    return ResponseEntity.ok(productVisionResponseConverter.toProductVisionResponse(productVision));
  }
}
