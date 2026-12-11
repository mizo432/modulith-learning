package undecided.agiloom.sprintExecution.internal.query;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.supporting.snowflake.SnowflakeId;

/** タスク（INF-SP-10）の参照サービス。 */
@Service
@Transactional(readOnly = true)
public class TaskQueryService {

  private final TaskRepository taskRepository;

  public TaskQueryService(TaskRepository taskRepository) {
    this.taskRepository = taskRepository;
  }

  public Optional<Task> findById(SnowflakeId id) {
    return taskRepository.findById(id);
  }
}
