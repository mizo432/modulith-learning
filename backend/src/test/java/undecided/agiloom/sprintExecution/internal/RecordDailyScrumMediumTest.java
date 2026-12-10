package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.command.RecordDailyScrumCommand;
import undecided.agiloom.sprintExecution.internal.command.RecordDailyScrumCommandService;
import undecided.agiloom.sprintExecution.internal.query.DailyScrumQueryService;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.DailyScrum;
import undecided.agiloom.sprintExecution.spi.DailyScrumRecorded;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RecordDailyScrumMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("デイリースクラム記録の統合テスト（UC-SP-016）")
class RecordDailyScrumMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    DailyScrumEventRecorder dailyScrumEventRecorder() {
      return new DailyScrumEventRecorder();
    }
  }

  static class DailyScrumEventRecorder {
    @EventListener
    void on(DailyScrumRecorded event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ActivityRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);

  @Autowired private RecordDailyScrumCommandService recordDailyScrumCommandService;
  @Autowired private DailyScrumQueryService dailyScrumQueryService;
  @Autowired private DailyScrumRepository dailyScrumRepository;
  @Autowired private ActivityRepository activityRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;
  @Autowired private Clock clock;

  private long nextId = 960_000L;

  @BeforeEach
  void setUp() {
    activityRepository.deleteAll();
    dailyScrumRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint() {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(raw + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.ACTIVE)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(now)
            .updatedAt(now)
            .build());
    return id;
  }

  private RecordDailyScrumCommand record(SnowflakeId sprintId) {
    return RecordDailyScrumCommand.builder()
        .sprintId(sprintId)
        .yesterdayWork("ログインAPIを実装した")
        .todayWork("ログイン画面を実装する")
        .blockers("テスト環境が不安定")
        .goalStatus("Sprint Goal の達成見込みは順調")
        .planAdjustment("画面の実装を優先する")
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  @Test
  @DisplayName("デイリースクラムを記録したとき、入力内容・記録者・当日・version 0でDBに保存される")
  void shouldPersistDailyScrum() {
    SnowflakeId sprintId = createSprint();

    SnowflakeId id = recordDailyScrumCommandService.execute(record(sprintId));
    entityManager.flush();
    entityManager.clear();

    DailyScrum found = dailyScrumQueryService.findById(id).orElseThrow();
    assertThat(found.getSprintId()).isEqualTo(sprintId);
    assertThat(found.getTeamMemberId()).isEqualTo(ACTOR_ID);
    assertThat(found.getScrumDate()).isEqualTo(LocalDate.now(clock));
    assertThat(found.getYesterdayWork()).isEqualTo("ログインAPIを実装した");
    assertThat(found.getTodayWork()).isEqualTo("ログイン画面を実装する");
    assertThat(found.getBlockers()).isEqualTo("テスト環境が不安定");
    assertThat(found.getGoalStatus()).isEqualTo("Sprint Goal の達成見込みは順調");
    assertThat(found.getPlanAdjustment()).isEqualTo("画面の実装を優先する");
    assertThat(found.getVersion()).isZero();
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isEqualTo(found.getCreatedAt());
    assertThat(found.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("各項目が最大文字数ちょうどのとき、DBに保存できる")
  void shouldPersistMaxLengthTexts() {
    SnowflakeId sprintId = createSprint();
    RecordDailyScrumCommand command = record(sprintId);
    command.setGoalStatus("a".repeat(DailyScrum.GOAL_STATUS_MAX_LENGTH));
    command.setBlockers("b".repeat(DailyScrum.BLOCKERS_MAX_LENGTH));
    command.setPlanAdjustment("c".repeat(DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH));
    command.setYesterdayWork("d".repeat(DailyScrum.YESTERDAY_WORK_MAX_LENGTH));
    command.setTodayWork("e".repeat(DailyScrum.TODAY_WORK_MAX_LENGTH));

    SnowflakeId id = recordDailyScrumCommandService.execute(command);
    entityManager.flush();
    entityManager.clear();

    DailyScrum found = dailyScrumQueryService.findById(id).orElseThrow();
    assertThat(found.getGoalStatus()).hasSize(DailyScrum.GOAL_STATUS_MAX_LENGTH);
    assertThat(found.getBlockers()).hasSize(DailyScrum.BLOCKERS_MAX_LENGTH);
    assertThat(found.getPlanAdjustment()).hasSize(DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH);
    assertThat(found.getYesterdayWork()).hasSize(DailyScrum.YESTERDAY_WORK_MAX_LENGTH);
    assertThat(found.getTodayWork()).hasSize(DailyScrum.TODAY_WORK_MAX_LENGTH);
  }

  @Test
  @DisplayName("デイリースクラムを記録したとき、デイリースクラム記録のアクティビティがDBに記録される")
  void shouldPersistActivity() {
    SnowflakeId sprintId = createSprint();

    recordDailyScrumCommandService.execute(record(sprintId));
    entityManager.flush();
    entityManager.clear();

    List<Activity> activities = activityRepository.findBySprintId(sprintId);
    assertThat(activities).hasSize(1);
    Activity activity = activities.get(0);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.DAILY_SCRUM_RECORDED);
    assertThat(activity.getDescription()).isEqualTo("デイリースクラムを記録: " + LocalDate.now(clock));
  }

  @Test
  @DisplayName("デイリースクラムを記録したとき、DailyScrumRecordedとActivityRecordedイベントが発行される")
  void shouldPublishEvents() {
    SnowflakeId sprintId = createSprint();

    SnowflakeId id = recordDailyScrumCommandService.execute(record(sprintId));

    assertThat(RECORDED_EVENTS).hasSize(2);
    assertThat(RECORDED_EVENTS.get(0)).isInstanceOf(DailyScrumRecorded.class);
    DailyScrumRecorded recorded = (DailyScrumRecorded) RECORDED_EVENTS.get(0);
    assertThat(recorded.dailyScrumId()).isEqualTo(id);
    assertThat(recorded.sprintId()).isEqualTo(sprintId);
    assertThat(recorded.goalStatus()).isEqualTo("Sprint Goal の達成見込みは順調");
    assertThat(recorded.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(RECORDED_EVENTS.get(1)).isInstanceOf(ActivityRecorded.class);
    assertThat(((ActivityRecorded) RECORDED_EVENTS.get(1)).activityType())
        .isEqualTo(ActivityType.DAILY_SCRUM_RECORDED);
  }

  @Test
  @DisplayName("同じスプリントで同じ日に2回記録したとき、2回目はIllegalStateExceptionとなり記録は1件のまま")
  void shouldRejectSecondRecordOnSameDay() {
    SnowflakeId sprintId = createSprint();
    recordDailyScrumCommandService.execute(record(sprintId));
    entityManager.flush();
    RECORDED_EVENTS.clear();

    assertThatThrownBy(() -> recordDailyScrumCommandService.execute(record(sprintId)))
        .isInstanceOf(IllegalStateException.class);
    entityManager.flush();
    assertThat(dailyScrumRepository.count()).isEqualTo(1);
    assertThat(activityRepository.findBySprintId(sprintId)).hasSize(1);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別のスプリントに同じ日の記録があっても、記録できる")
  void shouldAllowSameDayForAnotherSprint() {
    SnowflakeId sprintA = createSprint();
    SnowflakeId sprintB = createSprint();
    recordDailyScrumCommandService.execute(record(sprintA));
    entityManager.flush();

    SnowflakeId id = recordDailyScrumCommandService.execute(record(sprintB));
    entityManager.flush();
    entityManager.clear();

    assertThat(dailyScrumQueryService.findById(id).orElseThrow().getSprintId()).isEqualTo(sprintB);
    assertThat(dailyScrumRepository.count()).isEqualTo(2);
  }

  @Test
  @DisplayName("同じ日の記録が論理削除済みしかないとき、記録できる")
  void shouldAllowWhenOnlyDeletedRecordExists() {
    SnowflakeId sprintId = createSprint();
    LocalDateTime now = LocalDateTime.now(clock);
    dailyScrumRepository.save(
        DailyScrum.builder()
            .id(SnowflakeId.of(nextId++))
            .sprintId(sprintId)
            .teamMemberId(ACTOR_ID)
            .scrumDate(LocalDate.now(clock))
            .goalStatus("削除済みの記録")
            .createdAt(now)
            .updatedAt(now)
            .deletedAt(now)
            .build());
    entityManager.flush();

    SnowflakeId id = recordDailyScrumCommandService.execute(record(sprintId));
    entityManager.flush();
    entityManager.clear();

    DailyScrum found = dailyScrumQueryService.findById(id).orElseThrow();
    assertThat(found.getDeletedAt()).isNull();
    assertThat(dailyScrumRepository.count()).isEqualTo(2);
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり何も保存されない")
  void shouldThrowNotFoundWhenSprintMissing() {
    SnowflakeId missing = SnowflakeId.of(nextId++);

    assertThatThrownBy(() -> recordDailyScrumCommandService.execute(record(missing)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(dailyScrumRepository.count()).isZero();
    assertThat(activityRepository.findBySprintId(missing)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
