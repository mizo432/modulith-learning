package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

/** Stakeholderエンティティのリポジトリ。 */
public interface StakeholderRepository extends JpaRepository<Stakeholder, SnowflakeId> {}
