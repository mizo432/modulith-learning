package undecided.agiloom.sprintExecution.internal;

import java.util.List;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.supporting.snowflake.SnowflakeId;

/** タスク割り当て（INF-SP-11）のリポジトリ。 */
public interface TaskAssignmentRepository extends CrudRepository<TaskAssignment, SnowflakeId> {

  List<TaskAssignment> findByTaskId(SnowflakeId taskId);
}
