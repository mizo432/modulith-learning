package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.SprintScopeChangeRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.ScopeChangeType;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;
import undecided.agiloom.sprintExecution.spi.SprintScopeChangeRecorded;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Sprint Scope Change 記録コマンドサービス（UC-SP-024）。
 *
 * <p>Urgent タスクの追加・削除による Sprint 範囲の変更を記録する（BUC-SP-06 制約3）。記録だけを行い、タスク自体は変更しない。
 * 同じタスクの最新の記録と矛盾する変更（範囲内のタスクの追加、範囲外のタスクの削除）は状態不整合とする。記録後に
 * {@link SprintScopeChangeRecorded} を発行する。
 */
@Service
@Transactional
public class RecordSprintScopeChangeCommandService {

  private final SprintRepository sprintRepository;
  private final TaskRepository taskRepository;
  private final SprintScopeChangeRepository sprintScopeChangeRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RecordSprintScopeChangeCommandService(
      SprintRepository sprintRepository,
      TaskRepository taskRepository,
      SprintScopeChangeRepository sprintScopeChangeRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.taskRepository = taskRepository;
    this.sprintScopeChangeRepository = sprintScopeChangeRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Sprint 範囲の変更を記録する。
   *
   * @param command 記録内容
   * @return 記録のID
   * @throws IllegalArgumentException 入力が不足・不正な場合
   * @throws EntityNotFoundException 対象スプリントまたは Urgent タスクが存在しない（論理削除済み・別スプリント・URGENT
   *     以外を含む）場合
   * @throws IllegalStateException 最新の記録と矛盾する変更種別の場合
   */
  public SnowflakeId execute(@NonNull RecordSprintScopeChangeCommand command) {
    SnowflakeId sprintId = SprintScopeChangeInputs.requireNonNull(command.getSprintId(), "sprintId");
    SnowflakeId taskId = SprintScopeChangeInputs.requireNonNull(command.getTaskId(), "taskId");
    ScopeChangeType changeType =
        SprintScopeChangeInputs.requireNonNull(command.getChangeType(), "changeType");
    SnowflakeId actorId =
        SprintScopeChangeInputs.requireNonNull(command.getActorEmployeeId(), "actorEmployeeId");
    @Nullable String reason = SprintScopeChangeInputs.checkReason(command.getReason());

    Sprints.requireNotDeleted(sprintRepository, sprintId);
    Tasks.requireActiveUrgent(taskRepository, sprintId, taskId);
    requireConsistentWithLatest(taskId, changeType);

    LocalDateTime now = LocalDateTime.now(clock);
    SprintScopeChange saved =
        sprintScopeChangeRepository.save(
            SprintScopeChange.record(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                taskId,
                changeType,
                reason,
                actorId,
                now));

    eventPublisher.publishEvent(
        new SprintScopeChangeRecorded(
            saved.getId(),
            saved.getSprintId(),
            saved.getTaskId(),
            saved.getChangeType(),
            saved.getReason(),
            saved.getChangedBy(),
            now));
    return saved.getId();
  }

  /**
   * 最新の記録が追加ならタスクは範囲内、記録がないか削除なら範囲外とみなし、範囲内への追加と範囲外からの削除を拒否する。
   *
   * @throws IllegalStateException 最新の記録と矛盾する変更種別の場合
   */
  private void requireConsistentWithLatest(SnowflakeId taskId, ScopeChangeType changeType) {
    Optional<SprintScopeChange> latest =
        sprintScopeChangeRepository.findFirstByTaskIdOrderByChangedAtDescIdDesc(taskId);
    boolean inScope =
        latest.map(change -> change.getChangeType() == ScopeChangeType.ADD).orElse(false);
    switch (changeType) {
      case ADD -> {
        if (inScope) {
          throw new IllegalStateException(
              "Task is already added to the sprint scope: " + taskId.value());
        }
      }
      case REMOVE -> {
        if (!inScope) {
          throw new IllegalStateException("Task is not in the sprint scope: " + taskId.value());
        }
      }
    }
  }
}
