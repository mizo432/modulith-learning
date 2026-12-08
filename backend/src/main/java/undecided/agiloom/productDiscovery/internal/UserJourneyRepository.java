package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.UserJourney;
import undecided.supporting.snowflake.SnowflakeId;

/** UserJourneyエンティティのリポジトリ。 */
public interface UserJourneyRepository extends JpaRepository<UserJourney, SnowflakeId> {}
