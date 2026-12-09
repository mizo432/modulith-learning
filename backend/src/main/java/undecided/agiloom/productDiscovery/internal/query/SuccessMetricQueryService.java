package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.SuccessMetricRepository;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class SuccessMetricQueryService {

  private final SuccessMetricRepository successMetricRepository;

  public SuccessMetricQueryService(SuccessMetricRepository successMetricRepository) {
    this.successMetricRepository = successMetricRepository;
  }

  public Optional<SuccessMetric> findById(@NonNull SnowflakeId id) {
    return successMetricRepository.findById(id);
  }
}
