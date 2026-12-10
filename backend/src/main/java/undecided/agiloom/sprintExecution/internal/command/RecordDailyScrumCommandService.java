package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.DailyScrumRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.DailyScrum;
import undecided.agiloom.sprintExecution.spi.DailyScrumRecorded;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * デイリースクラム記録コマンドサービス（UC-SP-016）。
 *
 * <p>スプリントに当日（Clock のゾーンでの日付）のデイリースクラムの記録を追加し、アクティビティ（INF-SP-07、
 * DAILY_SCRUM_RECORDED）を記録する。記録後に EVT-SP-013（{@link DailyScrumRecorded}）、アクティビティの記録後に
 * EVT-SP-016（{@link ActivityRecorded}）を発行する。
 */
@Service
@Transactional
public class RecordDailyScrumCommandService {

  private final SprintRepository sprintRepository;
  private final DailyScrumRepository dailyScrumRepository;
  private final ActivityRepository activityRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RecordDailyScrumCommandService(
      SprintRepository sprintRepository,
      DailyScrumRepository dailyScrumRepository,
      ActivityRepository activityRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.dailyScrumRepository = dailyScrumRepository;
    this.activityRepository = activityRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * デイリースクラムを記録する。
   *
   * @param command 記録内容
   * @return 記録のID
   * @throws IllegalArgumentException 入力が不足・不正な場合
   * @throws EntityNotFoundException 対象スプリントが存在しない（論理削除済みを含む）場合
   * @throws IllegalStateException 同じスプリントに当日の記録が既にある場合
   */
  public SnowflakeId execute(@NonNull RecordDailyScrumCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId actorId = require(command.getActorEmployeeId(), "actorEmployeeId");
    String goalStatus = DailyScrumInputs.checkGoalStatus(command.getGoalStatus());
    String yesterdayWork = DailyScrumInputs.checkYesterdayWork(command.getYesterdayWork());
    String todayWork = DailyScrumInputs.checkTodayWork(command.getTodayWork());
    String blockers = DailyScrumInputs.checkBlockers(command.getBlockers());
    String planAdjustment = DailyScrumInputs.checkPlanAdjustment(command.getPlanAdjustment());

    Sprints.requireNotDeleted(sprintRepository, sprintId);

    LocalDateTime now = LocalDateTime.now(clock);
    LocalDate today = LocalDate.now(clock);
    if (dailyScrumRepository.existsBySprintIdAndScrumDateAndDeletedAtIsNull(sprintId, today)) {
      throw new IllegalStateException(
          "Daily scrum is already recorded for sprint " + sprintId.value() + " on " + today);
    }

    DailyScrum saved =
        dailyScrumRepository.save(
            DailyScrum.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                actorId,
                today,
                yesterdayWork,
                todayWork,
                blockers,
                goalStatus,
                planAdjustment,
                now));

    Activity activity =
        activityRepository.save(
            Activity.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                actorId,
                ActivityType.DAILY_SCRUM_RECORDED,
                "デイリースクラムを記録: " + today,
                null,
                now));

    eventPublisher.publishEvent(
        new DailyScrumRecorded(
            saved.getId(),
            saved.getSprintId(),
            saved.getScrumDate(),
            saved.getYesterdayWork(),
            saved.getTodayWork(),
            saved.getBlockers(),
            saved.getGoalStatus(),
            saved.getPlanAdjustment(),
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
      throw new IllegalArgumentException("DailyScrum " + name + " must not be null");
    }
    return value;
  }
}
