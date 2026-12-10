package undecided.agiloom.sprintExecution.internal.query;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.DependencyRepository;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.supporting.snowflake.SnowflakeId;

/** 依存関係の参照サービス（UC-SP-012 の定義結果の再読込用）。 */
@Service
@Transactional(readOnly = true)
public class DependencyQueryService {

  private final DependencyRepository dependencyRepository;

  public DependencyQueryService(DependencyRepository dependencyRepository) {
    this.dependencyRepository = dependencyRepository;
  }

  public Optional<Dependency> findById(SnowflakeId id) {
    return dependencyRepository.findById(id);
  }
}
