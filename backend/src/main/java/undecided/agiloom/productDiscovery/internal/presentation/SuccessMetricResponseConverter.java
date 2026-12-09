package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;

/** SuccessMetricエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class SuccessMetricResponseConverter {

  public SuccessMetricResponse toSuccessMetricResponse(SuccessMetric successMetric) {
    return SuccessMetricResponse.builder()
        .id(successMetric.getId())
        .productGoalId(successMetric.getProductGoalId())
        .name(successMetric.getName())
        .definition(successMetric.getDefinition())
        .unit(successMetric.getUnit())
        .baseline(successMetric.getBaseline())
        .targetValue(successMetric.getTargetValue())
        .dataSource(successMetric.getDataSource())
        .updateFrequency(successMetric.getUpdateFrequency())
        .createdAt(successMetric.getCreatedAt())
        .updatedAt(successMetric.getUpdatedAt())
        .build();
  }
}
