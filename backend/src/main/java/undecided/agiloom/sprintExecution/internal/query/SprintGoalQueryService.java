package undecided.agiloom.sprintExecution.internal.query;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintGoalRepository;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Goalの参照サービス。 */
@Service
@Transactional(readOnly = true)
public class SprintGoalQueryService {

  private final SprintGoalRepository sprintGoalRepository;

  public SprintGoalQueryService(SprintGoalRepository sprintGoalRepository) {
    this.sprintGoalRepository = sprintGoalRepository;
  }

  public Optional<SprintGoal> findById(SnowflakeId id) {
    return sprintGoalRepository.findById(id);
  }
}
