package undecided.agiloom.productDiscovery.internal;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** ProductGoalエンティティのリポジトリ。 */
public interface ProductGoalRepository extends JpaRepository<ProductGoal, SnowflakeId> {

  List<ProductGoal> findByProductVisionId(SnowflakeId productVisionId, Sort sort);

  List<ProductGoal> findByStatus(ProductGoalStatus status, Sort sort);

  List<ProductGoal> findByProductVisionIdAndStatus(
      SnowflakeId productVisionId, ProductGoalStatus status, Sort sort);
}
