package undecided.agiloom.sprintExecution.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprint;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprintQuery;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link RetrospectiveTargetSprintQuery} の実装（UC-AD-017 前置条件）。
 *
 * <p>論理削除済みのスプリントは存在しないものとして扱う（ReviewTargetSprintQueryImpl と同じ扱い）。UC の前置条件は存在だけを求める
 * ため、状態は問わない。
 */
@Service
class RetrospectiveTargetSprintQueryImpl implements RetrospectiveTargetSprintQuery {

  private final SprintRepository sprintRepository;

  RetrospectiveTargetSprintQueryImpl(SprintRepository sprintRepository) {
    this.sprintRepository = sprintRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<RetrospectiveTargetSprint> findById(SnowflakeId sprintId) {
    return sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .map(sprint -> new RetrospectiveTargetSprint(sprint.getId(), sprint.getProductId()));
  }
}
