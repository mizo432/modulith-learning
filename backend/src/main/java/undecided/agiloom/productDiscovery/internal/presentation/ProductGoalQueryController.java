package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.query.ProductGoalQueryService;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goalの参照系API（UC-DIS-006）。 */
@RestController
@RequestMapping("/api/v1/product-goals")
public class ProductGoalQueryController {

  private final ProductGoalQueryService productGoalQueryService;
  private final ProductGoalResponseConverter productGoalResponseConverter;

  public ProductGoalQueryController(
      ProductGoalQueryService productGoalQueryService,
      ProductGoalResponseConverter productGoalResponseConverter) {
    this.productGoalQueryService = productGoalQueryService;
    this.productGoalResponseConverter = productGoalResponseConverter;
  }

  /** Product Goalの一覧を取得する。条件は任意で、未指定の条件では絞り込まない。 */
  @GetMapping
  @Transactional(readOnly = true)
  public List<ProductGoalResponse> getProductGoals(
      @RequestParam(required = false) String productVisionId,
      @RequestParam(required = false) ProductGoalStatus status) {
    SnowflakeId visionId =
        productVisionId == null ? null : SnowflakeId.of(Long.parseLong(productVisionId));
    return productGoalQueryService.search(visionId, status).stream()
        .map(productGoalResponseConverter::toProductGoalResponse)
        .toList();
  }

  /** IDを指定してProduct Goalを取得する。 */
  @GetMapping("/{id}")
  @Transactional(readOnly = true)
  public ProductGoalResponse getProductGoal(@PathVariable String id) {
    ProductGoal productGoal =
        productGoalQueryService
            .findById(SnowflakeId.of(Long.parseLong(id)))
            .orElseThrow(() -> new EntityNotFoundException("Product Goal not found: " + id));
    return productGoalResponseConverter.toProductGoalResponse(productGoal);
  }
}
