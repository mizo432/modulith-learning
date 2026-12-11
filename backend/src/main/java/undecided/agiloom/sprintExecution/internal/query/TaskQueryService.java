package undecided.agiloom.sprintExecution.internal.query;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.TaskAssignmentRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.supporting.snowflake.SnowflakeId;

/** タスク（INF-SP-10）とタスク割り当て（INF-SP-11）の参照サービス。 */
@Service
@Transactional(readOnly = true)
public class TaskQueryService {

  private final TaskRepository taskRepository;
  private final TaskAssignmentRepository taskAssignmentRepository;

  public TaskQueryService(
      TaskRepository taskRepository, TaskAssignmentRepository taskAssignmentRepository) {
    this.taskRepository = taskRepository;
    this.taskAssignmentRepository = taskAssignmentRepository;
  }

  public Optional<Task> findById(SnowflakeId id) {
    return taskRepository.findById(id);
  }

  /** タスクの担当割り当てを返す。担当者がいない場合は空。 */
  public List<TaskAssignment> findAssignments(SnowflakeId taskId) {
    return taskAssignmentRepository.findByTaskId(taskId);
  }
}
