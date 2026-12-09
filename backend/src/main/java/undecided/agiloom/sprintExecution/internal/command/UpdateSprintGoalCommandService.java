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
import undecided.agiloom.sprintExecution.spi.SprintGoalUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Goal更新コマンドサービス（UC-SP-005）。
 *
 * <p>スプリントに設定済みの Sprint Goal（INF-SP-02）の目的・関連項目を全項目更新し、EVT-SP-004（{@link
 * SprintGoalUpdated}）を発行する。
 */
@Service
@Transactional
public class UpdateSprintGoalCommandService {

  private final SprintRepository sprintRepository;
  private final SprintGoalRepository sprintGoalRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateSprintGoalCommandService(
      SprintRepository sprintRepository,
      SprintGoalRepository sprintGoalRepository,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.sprintGoalRepository = sprintGoalRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Sprint Goalを更新する。
   *
   * @param command 更新内容
   * @return 更新したSprint GoalのID
   * @throws IllegalArgumentException 入力が不正な場合
   * @throws EntityNotFoundException 対象スプリントまたは Sprint Goal が存在しない（論理削除済みを含む）場合
   */
  public SnowflakeId execute(@NonNull UpdateSprintGoalCommand command) {
    SnowflakeId sprintId = command.getSprintId();
    if (sprintId == null) {
      throw new IllegalArgumentException("Sprint Goal sprintId must not be null");
    }
    // 目的は UC-SP-005 の制約 1・2 で必須・500 文字以内。関連項目の規則は設定時（UC-SP-004）と同じ
    String goalDescription = SprintGoalInputs.checkGoalDescription(command.getGoalDescription());
    String relatedItems = SprintGoalInputs.checkRelatedItems(command.getRelatedItems());

    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    SprintGoal sprintGoal =
        sprintGoalRepository
            .findBySprintId(sprintId)
            .filter(goal -> goal.getDeletedAt() == null)
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Sprint Goal not found for sprint: " + sprintId.value()));

    LocalDateTime now = LocalDateTime.now(clock);
    sprintGoal.update(goalDescription, relatedItems, now);
    SprintGoal saved = sprintGoalRepository.save(sprintGoal);

    eventPublisher.publishEvent(
        new SprintGoalUpdated(
            saved.getId(),
            saved.getSprintId(),
            saved.getGoalDescription(),
            saved.getRelatedItems(),
            now));
    return saved.getId();
  }
}
