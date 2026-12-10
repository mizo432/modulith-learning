package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.ExperimentPlanRepository;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験計画参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class ExperimentPlanQueryService {

  private final ExperimentPlanRepository experimentPlanRepository;

  public ExperimentPlanQueryService(ExperimentPlanRepository experimentPlanRepository) {
    this.experimentPlanRepository = experimentPlanRepository;
  }

  public Optional<ExperimentPlan> findById(@NonNull SnowflakeId id) {
    return experimentPlanRepository.findById(id);
  }
}
