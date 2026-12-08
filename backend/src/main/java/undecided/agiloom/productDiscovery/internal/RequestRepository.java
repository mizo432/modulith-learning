package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.Request;
import undecided.supporting.snowflake.SnowflakeId;

/** Requestエンティティのリポジトリ。 */
public interface RequestRepository extends JpaRepository<Request, SnowflakeId> {}
