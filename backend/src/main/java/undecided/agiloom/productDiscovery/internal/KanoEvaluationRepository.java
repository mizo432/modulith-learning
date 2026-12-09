package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/** KanoEvaluationエンティティのリポジトリ。 */
public interface KanoEvaluationRepository extends JpaRepository<KanoEvaluation, SnowflakeId> {}
