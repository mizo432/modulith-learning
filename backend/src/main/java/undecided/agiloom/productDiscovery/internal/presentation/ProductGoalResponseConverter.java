package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.ProductGoal;

/** ProductGoalエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class ProductGoalResponseConverter {

  public ProductGoalResponse toProductGoalResponse(ProductGoal productGoal) {
    return ProductGoalResponse.builder()
        .id(productGoal.getId())
        .productVisionId(productGoal.getProductVisionId())
        .title(productGoal.getTitle())
        .description(productGoal.getDescription())
        .startDate(productGoal.getStartDate())
        .endDate(productGoal.getEndDate())
        .status(productGoal.getStatus())
        .createdAt(productGoal.getCreatedAt())
        .updatedAt(productGoal.getUpdatedAt())
        .build();
  }
}
