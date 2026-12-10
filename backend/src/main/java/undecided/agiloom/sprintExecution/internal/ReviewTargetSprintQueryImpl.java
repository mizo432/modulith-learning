package undecided.agiloom.sprintExecution.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link ReviewTargetSprintQuery} の実装（UC-SR-001 前置条件・制約1）。
 *
 * <p>終了済みとするのは完了（COMPLETED）した Sprint のみで、中止（CANCELLED）は終了として扱わない。
 */
@Service
class ReviewTargetSprintQueryImpl implements ReviewTargetSprintQuery {

  private final SprintRepository sprintRepository;

  ReviewTargetSprintQueryImpl(SprintRepository sprintRepository) {
    this.sprintRepository = sprintRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<ReviewTargetSprint> findById(SnowflakeId sprintId) {
    return sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .map(
            sprint ->
                new ReviewTargetSprint(
                    sprint.getId(),
                    sprint.getTeamId(),
                    sprint.getStatus() == SprintStatus.COMPLETED));
  }
}
