package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.supporting.snowflake.SnowflakeId;

/** コマンドの対象スプリントの取得。 */
final class Sprints {

  private Sprints() {}

  /**
   * 論理削除されていないスプリントを返す。
   *
   * @throws EntityNotFoundException スプリントが存在しない（論理削除済みを含む）場合
   */
  static Sprint requireNotDeleted(SprintRepository sprintRepository, SnowflakeId sprintId) {
    return sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
  }
}
