package undecided.agiloom.sprintExecution.internal.query;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintScopeChangeRepository;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Scope Change（INF-SP-13）の参照サービス（UC-SP-024 の記録結果の返却に使う）。 */
@Service
@Transactional(readOnly = true)
public class SprintScopeChangeQueryService {

  private final SprintScopeChangeRepository sprintScopeChangeRepository;

  public SprintScopeChangeQueryService(SprintScopeChangeRepository sprintScopeChangeRepository) {
    this.sprintScopeChangeRepository = sprintScopeChangeRepository;
  }

  public Optional<SprintScopeChange> findById(SnowflakeId id) {
    return sprintScopeChangeRepository.findById(id);
  }
}
