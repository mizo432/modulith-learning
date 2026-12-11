package undecided.agiloom.sprintExecution.internal;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

/** タスク（INF-SP-10）のリポジトリ。 */
public interface TaskRepository extends CrudRepository<Task, SnowflakeId> {

  /**
   * スプリントの論理削除されていない Urgent タスクを返す（UC-SP-022）。
   *
   * <p>優先順位は数値が小さいほど高い（INF-SP-10）ため昇順に並べ、未設定は最後にする。同じ優先順位は作成日時、さらに ID の昇順で
   * 並べて順序を一意にする。
   *
   * @param sprintId 対象スプリントのID
   * @return Urgent タスクの一覧
   */
  @Query(
      "SELECT t FROM Task t WHERE t.sprintId = :sprintId"
          + " AND t.taskType = undecided.agiloom.sprintExecution.spi.TaskType.URGENT"
          + " AND t.deletedAt IS NULL"
          + " ORDER BY t.priority ASC NULLS LAST, t.createdAt ASC, t.id ASC")
  List<Task> findActiveUrgentTasksBySprintId(@Param("sprintId") SnowflakeId sprintId);
}
