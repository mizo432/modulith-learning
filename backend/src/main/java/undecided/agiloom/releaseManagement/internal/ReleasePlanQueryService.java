package undecided.agiloom.releaseManagement.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/** リリース計画の参照サービス。 */
@Service
@Transactional(readOnly = true)
class ReleasePlanQueryService {

  private final ReleasePlanRepository releasePlanRepository;

  ReleasePlanQueryService(ReleasePlanRepository releasePlanRepository) {
    this.releasePlanRepository = releasePlanRepository;
  }

  /** ID でリリース計画を返す。 */
  Optional<ReleasePlan> findById(SnowflakeId id) {
    return releasePlanRepository.findById(id);
  }
}
