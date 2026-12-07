package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goal参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class ProductGoalQueryService {

  private final ProductGoalRepository productGoalRepository;

  public ProductGoalQueryService(ProductGoalRepository productGoalRepository) {
    this.productGoalRepository = productGoalRepository;
  }

  public Optional<ProductGoal> findById(@NonNull SnowflakeId id) {
    return productGoalRepository.findById(id);
  }
}
