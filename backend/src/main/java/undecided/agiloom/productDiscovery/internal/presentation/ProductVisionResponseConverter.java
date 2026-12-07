package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.ProductVision;

/** ProductVisionエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class ProductVisionResponseConverter {

  public ProductVisionResponse toProductVisionResponse(ProductVision productVision) {
    return ProductVisionResponse.builder()
        .id(productVision.getId())
        .targetUsers(productVision.getTargetUsers())
        .problem(productVision.getProblem())
        .futureVision(productVision.getFutureVision())
        .status(productVision.getStatus())
        .createdAt(productVision.getCreatedAt())
        .updatedAt(productVision.getUpdatedAt())
        .build();
  }
}
