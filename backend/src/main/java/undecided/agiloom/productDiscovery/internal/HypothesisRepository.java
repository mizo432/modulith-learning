package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.supporting.snowflake.SnowflakeId;

/** Hypothesisエンティティのリポジトリ。 */
public interface HypothesisRepository extends JpaRepository<Hypothesis, SnowflakeId> {}
