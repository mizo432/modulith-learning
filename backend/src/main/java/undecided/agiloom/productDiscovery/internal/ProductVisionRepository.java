package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.supporting.snowflake.SnowflakeId;

/** ProductVisionエンティティのリポジトリ。 */
public interface ProductVisionRepository extends JpaRepository<ProductVision, SnowflakeId> {}
