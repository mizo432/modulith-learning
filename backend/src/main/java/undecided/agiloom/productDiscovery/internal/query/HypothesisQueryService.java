package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class HypothesisQueryService {

  private final HypothesisRepository hypothesisRepository;

  public HypothesisQueryService(HypothesisRepository hypothesisRepository) {
    this.hypothesisRepository = hypothesisRepository;
  }

  public Optional<Hypothesis> findById(@NonNull SnowflakeId id) {
    return hypothesisRepository.findById(id);
  }
}
