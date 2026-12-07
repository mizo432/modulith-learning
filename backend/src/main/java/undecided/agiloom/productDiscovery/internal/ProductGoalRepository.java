package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.supporting.snowflake.SnowflakeId;

/** ProductGoalエンティティのリポジトリ。 */
public interface ProductGoalRepository extends JpaRepository<ProductGoal, SnowflakeId> {}
