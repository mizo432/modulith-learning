package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/** SuccessMetricエンティティのリポジトリ。 */
public interface SuccessMetricRepository extends JpaRepository<SuccessMetric, SnowflakeId> {}
