package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.StakeholderRepository;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

/** ステークホルダー参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class StakeholderQueryService {

  private final StakeholderRepository stakeholderRepository;

  public StakeholderQueryService(StakeholderRepository stakeholderRepository) {
    this.stakeholderRepository = stakeholderRepository;
  }

  public Optional<Stakeholder> findById(@NonNull SnowflakeId id) {
    return stakeholderRepository.findById(id);
  }
}
