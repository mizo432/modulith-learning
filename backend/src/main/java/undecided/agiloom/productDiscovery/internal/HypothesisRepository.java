package undecided.agiloom.productDiscovery.internal;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Hypothesisエンティティのリポジトリ。 */
public interface HypothesisRepository extends JpaRepository<Hypothesis, SnowflakeId> {

  List<Hypothesis> findByIssueId(SnowflakeId issueId, Sort sort);

  List<Hypothesis> findByStatus(HypothesisStatus status, Sort sort);

  List<Hypothesis> findByIssueIdAndStatus(
      SnowflakeId issueId, HypothesisStatus status, Sort sort);
}
