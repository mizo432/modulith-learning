package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.KanoEvaluationRepository;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class KanoEvaluationQueryService {

  private final KanoEvaluationRepository kanoEvaluationRepository;

  public KanoEvaluationQueryService(KanoEvaluationRepository kanoEvaluationRepository) {
    this.kanoEvaluationRepository = kanoEvaluationRepository;
  }

  public Optional<KanoEvaluation> findById(@NonNull SnowflakeId id) {
    return kanoEvaluationRepository.findById(id);
  }
}
