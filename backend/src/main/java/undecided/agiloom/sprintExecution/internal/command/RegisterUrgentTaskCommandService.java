package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.UrgentTaskRegistered;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Urgentタスク登録コマンドサービス（UC-SP-020）。
 *
 * <p>本番障害やセキュリティ脆弱性対応などの Urgent タスク（INF-SP-10、種類 URGENT）を、User Story に紐づけず
 * Sprint に直接、未着手（TODO）で登録する（BUC-SP-06 制約1・2）。登録後に {@link UrgentTaskRegistered} を発行する。
 */
@Service
@Transactional
public class RegisterUrgentTaskCommandService {

  private final SprintRepository sprintRepository;
  private final TaskRepository taskRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RegisterUrgentTaskCommandService(
      SprintRepository sprintRepository,
      TaskRepository taskRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.taskRepository = taskRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Urgent タスクを登録する。
   *
   * @param command 登録内容
   * @return 登録したタスクのID
   * @throws IllegalArgumentException 入力が不足・不正な場合
   * @throws EntityNotFoundException 対象スプリントが存在しない（論理削除済みを含む）場合
   */
  public SnowflakeId execute(@NonNull RegisterUrgentTaskCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId actorId = require(command.getActorEmployeeId(), "actorEmployeeId");
    String title = TaskInputs.checkTitle(command.getTitle());
    @Nullable String description = TaskInputs.checkDescription(command.getDescription());

    Sprints.requireNotDeleted(sprintRepository, sprintId);

    LocalDateTime now = LocalDateTime.now(clock);
    Task saved =
        taskRepository.save(
            Task.registerUrgent(
                snowflakeIdGenerator.nextIdValue(), sprintId, title, description, now));

    eventPublisher.publishEvent(
        new UrgentTaskRegistered(
            saved.getId(),
            saved.getSprintId(),
            saved.getTitle(),
            saved.getDescription(),
            actorId,
            now));
    return saved.getId();
  }

  private static <T> T require(@Nullable T value, String name) {
    if (value == null) {
      throw new IllegalArgumentException("Task " + name + " must not be null");
    }
    return value;
  }
}
