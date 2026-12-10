package undecided.agiloom.sprintExecution.internal.query;

import jakarta.persistence.EntityNotFoundException;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintGoalRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Goalの参照サービス。 */
@Service
@Transactional(readOnly = true)
public class SprintGoalQueryService {

  private final SprintRepository sprintRepository;
  private final SprintGoalRepository sprintGoalRepository;

  public SprintGoalQueryService(
      SprintRepository sprintRepository, SprintGoalRepository sprintGoalRepository) {
    this.sprintRepository = sprintRepository;
    this.sprintGoalRepository = sprintGoalRepository;
  }

  public Optional<SprintGoal> findById(SnowflakeId id) {
    return sprintGoalRepository.findById(id);
  }

  /**
   * スプリントの Sprint Goal を返す（UC-SR-001 基本フロー3）。
   *
   * @throws EntityNotFoundException スプリントが存在しない（論理削除済みを含む）場合
   */
  public Optional<SprintGoal> findBySprintId(SnowflakeId sprintId) {
    requireSprint(sprintId);
    return sprintGoalRepository.findBySprintId(sprintId);
  }

  private void requireSprint(SnowflakeId sprintId) {
    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
  }
}
