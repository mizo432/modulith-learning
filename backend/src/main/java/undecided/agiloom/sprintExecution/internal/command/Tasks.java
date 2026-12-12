package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

/** コマンドの対象タスクの取得。 */
final class Tasks {

  private Tasks() {}

  /**
   * 指定したスプリントに所属する、論理削除されていない Urgent タスクを返す。
   *
   * @throws EntityNotFoundException タスクが存在しない（論理削除済み・別スプリント・URGENT 以外を含む）場合
   */
  static Task requireActiveUrgent(
      TaskRepository taskRepository, SnowflakeId sprintId, SnowflakeId taskId) {
    return taskRepository
        .findById(taskId)
        .filter(found -> found.isActiveUrgentOf(sprintId))
        .orElseThrow(() -> new EntityNotFoundException("Task not found: " + taskId.value()));
  }
}
