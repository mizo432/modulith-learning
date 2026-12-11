package undecided.agiloom.sprintExecution.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoal;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoalQuery;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link ReviewSprintGoalQuery} の実装（UC-SR-005 基本フロー2）。
 *
 * <p>論理削除済みの Sprint Goal は未設定として扱う。
 */
@Service
class ReviewSprintGoalQueryImpl implements ReviewSprintGoalQuery {

  private final SprintGoalRepository sprintGoalRepository;

  ReviewSprintGoalQueryImpl(SprintGoalRepository sprintGoalRepository) {
    this.sprintGoalRepository = sprintGoalRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<ReviewSprintGoal> findBySprintId(SnowflakeId sprintId) {
    return sprintGoalRepository
        .findBySprintId(sprintId)
        .filter(goal -> goal.getDeletedAt() == null)
        .map(goal -> new ReviewSprintGoal(goal.getId(), goal.getGoalDescription()));
  }
}
