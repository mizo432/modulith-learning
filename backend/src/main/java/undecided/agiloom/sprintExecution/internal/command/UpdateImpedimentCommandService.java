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
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.ImpedimentUpdated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 障害更新コマンドサービス（UC-SP-010）。
 *
 * <p>障害（INF-SP-04）の解消状況（状態）と担当を更新し、アクティビティ（INF-SP-07）を記録する。解消済みへの遷移は
 * IMPEDIMENT_RESOLVED、それ以外は IMPEDIMENT_UPDATED とする。更新後に EVT-SP-009（{@link ImpedimentUpdated}）、
 * 記録後に EVT-SP-016（{@link ActivityRecorded}）を発行する。
 */
@Service
@Transactional
public class UpdateImpedimentCommandService {

  private final SprintRepository sprintRepository;
  private final ImpedimentRepository impedimentRepository;
  private final ActivityRepository activityRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public UpdateImpedimentCommandService(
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
   * 障害を更新する。
   *
   * @param command 更新内容
   * @return 更新した障害のID
   * @throws IllegalArgumentException 入力が不足している場合
   * @throws EntityNotFoundException 対象スプリントまたは障害が存在しない（論理削除済み・別スプリントを含む）場合
   * @throws IllegalStateException 許可されない状態遷移の場合
   */
  public SnowflakeId execute(@NonNull UpdateImpedimentCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId impedimentId = require(command.getImpedimentId(), "impedimentId");
    ImpedimentStatus status = require(command.getStatus(), "status");
    SnowflakeId actorId = require(command.getActorEmployeeId(), "actorEmployeeId");

    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    Impediment impediment =
        impedimentRepository
            .findById(impedimentId)
            .filter(found -> found.getDeletedAt() == null)
            .filter(found -> found.getSprintId().equals(sprintId))
            .orElseThrow(
                () -> new EntityNotFoundException("Impediment not found: " + impedimentId.value()));

    LocalDateTime now = LocalDateTime.now(clock);
    ImpedimentStatus before = impediment.getStatus();
    impediment.changeResolution(status, command.getAssigneeId(), now);
    Impediment saved = impedimentRepository.save(impediment);

    boolean resolved = before != ImpedimentStatus.RESOLVED && status == ImpedimentStatus.RESOLVED;
    Activity activity =
        activityRepository.save(
            Activity.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                actorId,
                resolved ? ActivityType.IMPEDIMENT_RESOLVED : ActivityType.IMPEDIMENT_UPDATED,
                (resolved ? "障害を解消: " : "障害を更新: ") + saved.getTitle(),
                null,
                now));

    eventPublisher.publishEvent(
        new ImpedimentUpdated(
            saved.getId(),
            saved.getSprintId(),
            saved.getStatus(),
            saved.getAssigneeId(),
            saved.getResolvedAt(),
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
