package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.TaskAssignmentRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.agiloom.sprintExecution.spi.UrgentTaskUpdated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Urgentタスク更新コマンドサービス（UC-SP-021）。
 *
 * <p>Urgent タスク（INF-SP-10、種類 URGENT）の進捗（状態）・担当者（INF-SP-11）・優先順位を更新する。状態は定義された遷移だけを
 * 許可する（COND-SP-04）。担当者は既存の割り当てとの差分で置き換え、続けて担当する人の割り当て日時を保つ。更新後に
 * {@link UrgentTaskUpdated} を発行する。
 */
@Service
@Transactional
public class UpdateUrgentTaskCommandService {

  private final SprintRepository sprintRepository;
  private final TaskRepository taskRepository;
  private final TaskAssignmentRepository taskAssignmentRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateUrgentTaskCommandService(
      SprintRepository sprintRepository,
      TaskRepository taskRepository,
      TaskAssignmentRepository taskAssignmentRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.taskRepository = taskRepository;
    this.taskAssignmentRepository = taskAssignmentRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Urgent タスクを更新する。
   *
   * @param command 更新内容
   * @return 更新したタスクのID
   * @throws IllegalArgumentException 入力が不足・不正な場合
   * @throws EntityNotFoundException 対象スプリントまたは Urgent タスクが存在しない（論理削除済み・別スプリント・URGENT
   *     以外を含む）場合
   * @throws IllegalStateException 許可されない状態遷移の場合
   */
  public SnowflakeId execute(@NonNull UpdateUrgentTaskCommand command) {
    SnowflakeId sprintId = TaskInputs.requireNonNull(command.getSprintId(), "sprintId");
    SnowflakeId taskId = TaskInputs.requireNonNull(command.getTaskId(), "taskId");
    TaskStatus status = TaskInputs.requireNonNull(command.getStatus(), "status");
    SnowflakeId actorId =
        TaskInputs.requireNonNull(command.getActorEmployeeId(), "actorEmployeeId");
    @Nullable Integer priority = TaskInputs.checkPriority(command.getPriority());
    List<SnowflakeId> assigneeIds = distinct(command.getAssigneeIds());

    Sprints.requireNotDeleted(sprintRepository, sprintId);
    Task task =
        taskRepository
            .findById(taskId)
            .filter(found -> found.getDeletedAt() == null)
            .filter(found -> found.getSprintId().equals(sprintId))
            .filter(Task::isUrgent)
            .orElseThrow(() -> new EntityNotFoundException("Task not found: " + taskId.value()));

    LocalDateTime now = LocalDateTime.now(clock);
    TaskStatus before = task.getStatus();
    task.update(status, priority, now);
    Task saved = taskRepository.save(task);
    replaceAssignments(saved.getId(), assigneeIds, now);

    eventPublisher.publishEvent(
        new UrgentTaskUpdated(
            saved.getId(),
            saved.getSprintId(),
            before,
            saved.getStatus(),
            assigneeIds,
            saved.getPriority(),
            saved.getCompletedAt(),
            actorId,
            now));
    return saved.getId();
  }

  /** 担当者の指定を、指定順を保ったまま重複を除いて返す。省略時は担当者なし。 */
  private static List<SnowflakeId> distinct(@Nullable List<SnowflakeId> assigneeIds) {
    if (assigneeIds == null) {
      return List.of();
    }
    return List.copyOf(new LinkedHashSet<>(assigneeIds));
  }

  /** 指定にない割り当てだけを削除し、未割り当ての担当者だけを追加する。両方にある割り当ては変更しない。 */
  private void replaceAssignments(
      SnowflakeId taskId, List<SnowflakeId> assigneeIds, LocalDateTime now) {
    List<TaskAssignment> existing = taskAssignmentRepository.findByTaskId(taskId);
    Set<SnowflakeId> assigned =
        Set.copyOf(existing.stream().map(TaskAssignment::getEmployeeId).toList());

    List<TaskAssignment> removed =
        existing.stream()
            .filter(assignment -> !assigneeIds.contains(assignment.getEmployeeId()))
            .toList();
    List<TaskAssignment> added =
        assigneeIds.stream()
            .filter(employeeId -> !assigned.contains(employeeId))
            .map(
                employeeId ->
                    TaskAssignment.assign(
                        snowflakeIdGenerator.nextIdValue(), taskId, employeeId, now))
            .toList();

    if (!removed.isEmpty()) {
      taskAssignmentRepository.deleteAll(removed);
    }
    if (!added.isEmpty()) {
      taskAssignmentRepository.saveAll(added);
    }
  }
}
