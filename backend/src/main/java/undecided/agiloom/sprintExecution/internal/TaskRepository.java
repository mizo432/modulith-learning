package undecided.agiloom.sprintExecution.internal;

import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

/** タスク（INF-SP-10）のリポジトリ。 */
public interface TaskRepository extends CrudRepository<Task, SnowflakeId> {}
