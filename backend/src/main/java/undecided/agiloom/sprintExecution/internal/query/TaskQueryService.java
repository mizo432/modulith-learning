package undecided.agiloom.sprintExecution.internal.query;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.TaskAssignmentRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.supporting.snowflake.SnowflakeId;

/** タスク（INF-SP-10）とタスク割り当て（INF-SP-11）の参照サービス（UC-SP-022 Urgentタスクを参照する）。 */
@Service
@Transactional(readOnly = true)
public class TaskQueryService {

  private final SprintRepository sprintRepository;
  private final TaskRepository taskRepository;
  private final TaskAssignmentRepository taskAssignmentRepository;

  public TaskQueryService(
      SprintRepository sprintRepository,
      TaskRepository taskRepository,
      TaskAssignmentRepository taskAssignmentRepository) {
    this.sprintRepository = sprintRepository;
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

  /**
   * スプリントの Urgent タスク一覧を、担当割り当てを付けて返す（論理削除済みは除く）。並び順は優先順位の昇順（未設定は最後）、作成日時・ID
   * の昇順。
   *
   * @throws EntityNotFoundException スプリントが存在しない（論理削除済みを含む）場合
   */
  public List<UrgentTaskView> findUrgentTasksBySprintId(@NonNull SnowflakeId sprintId) {
    Sprints.requireNotDeleted(sprintRepository, sprintId);
    List<Task> tasks = taskRepository.findActiveUrgentTasksBySprintId(sprintId);
    if (tasks.isEmpty()) {
      return List.of();
    }
    Map<SnowflakeId, List<TaskAssignment>> assignmentsByTaskId =
        taskAssignmentRepository.findByTaskIdIn(tasks.stream().map(Task::getId).toList()).stream()
            .collect(Collectors.groupingBy(TaskAssignment::getTaskId));
    return tasks.stream()
        .map(
            task ->
                new UrgentTaskView(
                    task, assignmentsByTaskId.getOrDefault(task.getId(), List.of())))
        .toList();
  }

  /**
   * スプリント内の Urgent タスクを、担当割り当てを付けて返す。
   *
   * @throws EntityNotFoundException スプリントまたは Urgent タスクが存在しない（論理削除済み・別スプリント・URGENT
   *     以外を含む）場合
   */
  public UrgentTaskView getUrgentTask(@NonNull SnowflakeId sprintId, @NonNull SnowflakeId taskId) {
    Sprints.requireNotDeleted(sprintRepository, sprintId);
    Task task =
        taskRepository
            .findById(taskId)
            .filter(found -> found.isActiveUrgentOf(sprintId))
            .orElseThrow(() -> new EntityNotFoundException("Task not found: " + taskId.value()));
    return new UrgentTaskView(task, taskAssignmentRepository.findByTaskId(taskId));
  }
}
