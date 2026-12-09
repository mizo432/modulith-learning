package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.ImpedimentRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentRegistered;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 障害登録コマンドサービス（UC-SP-009）。
 *
 * <p>スプリントに障害（INF-SP-04）を状態 NEW で登録し、アクティビティ（INF-SP-07、IMPEDIMENT_ADDED）を記録する。
 * 登録後に EVT-SP-008（{@link ImpedimentRegistered}）、記録後に EVT-SP-016（{@link ActivityRecorded}）を発行する。
 */
@Service
@Transactional
public class RegisterImpedimentCommandService {

  private final SprintRepository sprintRepository;
  private final ImpedimentRepository impedimentRepository;
  private final ActivityRepository activityRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RegisterImpedimentCommandService(
      SprintRepository sprintRepository,
      ImpedimentRepository impedimentRepository,
      ActivityRepository activityRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.impedimentRepository = impedimentRepository;
    this.activityRepository = activityRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 障害を登録する。
   *
   * @param command 登録内容
   * @return 登録した障害のID
   * @throws IllegalArgumentException 入力が不足・不正な場合
   * @throws EntityNotFoundException 対象スプリントが存在しない（論理削除済みを含む）場合
   */
  public SnowflakeId execute(@NonNull RegisterImpedimentCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId actorId = require(command.getActorEmployeeId(), "actorEmployeeId");
    String title = ImpedimentInputs.checkTitle(command.getTitle());
    String description = ImpedimentInputs.checkDescription(command.getDescription());
    String impact = ImpedimentInputs.checkImpact(command.getImpact());
    SnowflakeId assigneeId = command.getAssigneeId();

    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));

    LocalDateTime now = LocalDateTime.now(clock);
    Impediment saved =
        impedimentRepository.save(
            Impediment.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                title,
                description,
                impact,
                assigneeId,
                ImpedimentStatus.NEW,
                null,
                now,
                now,
                null));

    Activity activity =
        activityRepository.save(
            Activity.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                actorId,
                ActivityType.IMPEDIMENT_ADDED,
                "障害を登録: " + title,
                null,
                now));

    eventPublisher.publishEvent(
        new ImpedimentRegistered(
            saved.getId(),
            saved.getSprintId(),
            saved.getTitle(),
            saved.getDescription(),
            saved.getImpact(),
            saved.getAssigneeId(),
            actorId,
            now));
    eventPublisher.publishEvent(
        new ActivityRecorded(
            activity.getId(),
            activity.getSprintId(),
            activity.getActorId(),
            activity.getActivityType(),
            activity.getDescription(),
            activity.getTargetItemId(),
            now));
    return saved.getId();
  }

  private static <T> T require(@Nullable T value, String name) {
    if (value == null) {
      throw new IllegalArgumentException("Impediment " + name + " must not be null");
    }
    return value;
  }
}
