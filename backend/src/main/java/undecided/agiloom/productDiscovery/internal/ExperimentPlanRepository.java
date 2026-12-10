package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.supporting.snowflake.SnowflakeId;

/** ExperimentPlanエンティティのリポジトリ。 */
public interface ExperimentPlanRepository extends JpaRepository<ExperimentPlan, SnowflakeId> {}
