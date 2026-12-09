package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintGoalRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.agiloom.sprintExecution.spi.SprintGoalSet;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Sprint Goal設定コマンドサービス（UC-SP-004）。
 *
 * <p>既存のスプリントに対して Sprint Goal（INF-SP-02）を登録し、EVT-SP-003（{@link SprintGoalSet}）を発行する。
 * スプリントと Sprint Goal は 1 対 1 のため、設定済みのスプリントへの再設定は受け付けない（変更は UC-SP-005）。
 */
@Service
@Transactional
public class SetSprintGoalCommandService {

  private final SprintRepository sprintRepository;
  private final SprintGoalRepository sprintGoalRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public SetSprintGoalCommandService(
      SprintRepository sprintRepository,
      SprintGoalRepository sprintGoalRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.sprintGoalRepository = sprintGoalRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Sprint Goalを設定する。
   *
   * @param command 設定内容
   * @return 設定したSprint GoalのID
   * @throws IllegalArgumentException 入力が不正な場合
   * @throws EntityNotFoundException 対象スプリントが存在しない（論理削除済みを含む）場合
   * @throws IllegalStateException 対象スプリントに Sprint Goal が設定済みの場合
   */
  public SnowflakeId execute(@NonNull SetSprintGoalCommand command) {
    SnowflakeId sprintId = command.getSprintId();
    if (sprintId == null) {
      throw new IllegalArgumentException("Sprint Goal sprintId must not be null");
    }
    String goalDescription = SprintGoalInputs.checkGoalDescription(command.getGoalDescription());
    String relatedItems = SprintGoalInputs.checkRelatedItems(command.getRelatedItems());

    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    if (sprintGoalRepository.existsBySprintId(sprintId)) {
      throw new IllegalStateException(
          "Sprint Goal is already set for sprint: " + sprintId.value());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    SprintGoal sprintGoal =
        SprintGoal.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .sprintId(sprintId)
            .goalDescription(goalDescription)
            .relatedItems(relatedItems)
            .createdAt(now)
            .updatedAt(now)
            .build();
    SprintGoal saved = sprintGoalRepository.save(sprintGoal);

    eventPublisher.publishEvent(
        new SprintGoalSet(
            saved.getId(),
            saved.getSprintId(),
            saved.getGoalDescription(),
            saved.getRelatedItems(),
            now));
    return saved.getId();
  }
}
