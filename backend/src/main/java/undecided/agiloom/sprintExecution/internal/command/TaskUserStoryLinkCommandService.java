package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskUserStoryLinked;
import undecided.agiloom.sprintExecution.spi.TaskUserStoryUnlinked;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * タスクと User Story の関連のコマンドサービス（UC-SP-023 タスクとUser Storyの関連を設定・解除する）。
 *
 * <p>関連は任意で、タスクは User Story がなくても存在できる（BUC-SP-06 制約2）。User Story は他モジュールの概念のため、
 * 存在は対象スプリントの未削除の Sprint Backlog項目が持つ User Story ID で確かめる。関連の変更後に
 * {@link TaskUserStoryLinked} または {@link TaskUserStoryUnlinked} を発行する。
 */
@Service
@Transactional
public class TaskUserStoryLinkCommandService {

  private final SprintRepository sprintRepository;
  private final TaskRepository taskRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public TaskUserStoryLinkCommandService(
      SprintRepository sprintRepository,
      TaskRepository taskRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.taskRepository = taskRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * タスクを User Story と関連付ける。別の User Story に関連済みの場合は置き換える。
   *
   * @param command 関連付けの内容
   * @return 関連付けたタスクのID
   * @throws IllegalArgumentException 入力が不足している場合
   * @throws EntityNotFoundException 対象スプリント・タスク（論理削除済み・別スプリントを含む）、または対象スプリントの
   *     User Story が存在しない場合
   * @throws IllegalStateException 同じ User Story に関連済みの場合
   */
  public SnowflakeId link(@NonNull LinkTaskUserStoryCommand command) {
    SnowflakeId sprintId = TaskInputs.requireNonNull(command.getSprintId(), "sprintId");
    SnowflakeId taskId = TaskInputs.requireNonNull(command.getTaskId(), "taskId");
    SnowflakeId backlogItemId =
        TaskInputs.requireNonNull(command.getBacklogItemId(), "backlogItemId");
    SnowflakeId actorId =
        TaskInputs.requireNonNull(command.getActorEmployeeId(), "actorEmployeeId");

    Sprints.requireNotDeleted(sprintRepository, sprintId);
    Task task = requireActiveTask(sprintId, taskId);
    if (!sprintBacklogItemRepository.existsBySprintIdAndBacklogItemIdAndDeletedAtIsNull(
        sprintId, backlogItemId)) {
      throw new EntityNotFoundException("User story not found in sprint: " + backlogItemId.value());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    @Nullable SnowflakeId previous = task.getBacklogItemId();
    task.linkUserStory(backlogItemId, now);
    Task saved = taskRepository.save(task);

    eventPublisher.publishEvent(
        new TaskUserStoryLinked(
            saved.getId(), saved.getSprintId(), backlogItemId, previous, actorId, now));
    return saved.getId();
  }

  /**
   * タスクと User Story の関連を解除する。
   *
   * @param command 関連解除の内容
   * @return 関連を解除したタスクのID
   * @throws IllegalArgumentException 入力が不足している場合
   * @throws EntityNotFoundException 対象スプリントまたはタスク（論理削除済み・別スプリントを含む）が存在しない場合
   * @throws IllegalStateException User Story と関連していない場合
   */
  public SnowflakeId unlink(@NonNull UnlinkTaskUserStoryCommand command) {
    SnowflakeId sprintId = TaskInputs.requireNonNull(command.getSprintId(), "sprintId");
    SnowflakeId taskId = TaskInputs.requireNonNull(command.getTaskId(), "taskId");
    SnowflakeId actorId =
        TaskInputs.requireNonNull(command.getActorEmployeeId(), "actorEmployeeId");

    Sprints.requireNotDeleted(sprintRepository, sprintId);
    Task task = requireActiveTask(sprintId, taskId);

    LocalDateTime now = LocalDateTime.now(clock);
    @Nullable SnowflakeId previous = task.getBacklogItemId();
    task.unlinkUserStory(now);
    Task saved = taskRepository.save(task);

    // unlinkUserStory は関連がない場合に例外を投げるため、ここでは previous は必ず存在する
    eventPublisher.publishEvent(
        new TaskUserStoryUnlinked(
            saved.getId(), saved.getSprintId(), Objects.requireNonNull(previous), actorId, now));
    return saved.getId();
  }

  private Task requireActiveTask(SnowflakeId sprintId, SnowflakeId taskId) {
    return taskRepository
        .findById(taskId)
        .filter(found -> found.isActiveOf(sprintId))
        .orElseThrow(() -> new EntityNotFoundException("Task not found: " + taskId.value()));
  }
}
