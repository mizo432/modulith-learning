package undecided.agiloom.productDiscovery.internal;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/** KanoEvaluationエンティティのリポジトリ。 */
public interface KanoEvaluationRepository extends JpaRepository<KanoEvaluation, SnowflakeId> {

  List<KanoEvaluation> findByRequestId(SnowflakeId requestId, Sort sort);

  List<KanoEvaluation> findByClassification(KanoClassification classification, Sort sort);

  List<KanoEvaluation> findByRequestIdAndClassification(
      SnowflakeId requestId, KanoClassification classification, Sort sort);
}
