package undecided.agiloom.releaseManagement.internal;

import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

interface ReleasePlanRepository extends CrudRepository<ReleasePlan, SnowflakeId> {

  boolean existsByProductIdAndNameAndTargetVersion(
      SnowflakeId productId, String name, String targetVersion);
}
