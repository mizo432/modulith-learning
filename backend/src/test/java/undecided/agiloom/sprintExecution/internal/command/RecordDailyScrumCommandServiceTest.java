package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.DailyScrumRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.DailyScrum;
import undecided.agiloom.sprintExecution.spi.DailyScrumRecorded;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("デイリースクラム記録コマンドサービスの単体テスト（UC-SP-016）")
class RecordDailyScrumCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId DAILY_SCRUM_ID = SnowflakeId.of(6001L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  // 日付の境界（UTC では前日）を含む時刻にし、scrum_date が Clock のゾーンの当日になることを確かめる
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 8, 30);
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private DailyScrumRepository dailyScrumRepository;
  @Mock private ActivityRepository activityRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RecordDailyScrumCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new RecordDailyScrumCommandService(
            sprintRepository,
            dailyScrumRepository,
            activityRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3000L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private RecordDailyScrumCommand.RecordDailyScrumCommandBuilder validCommand() {
    return RecordDailyScrumCommand.builder()
        .sprintId(SPRINT_ID)
        .yesterdayWork("ログインAPIを実装した")
        .todayWork("ログイン画面を実装する")
        .blockers("テスト環境が不安定")
        .goalStatus("Sprint Goal の達成見込みは順調")
        .planAdjustment("画面の実装を優先し、帳票は次の日に回す")
        .actorEmployeeId(ACTOR_ID);
  }

  private void givenRecordable() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(dailyScrumRepository.existsBySprintIdAndScrumDateAndDeletedAtIsNull(SPRINT_ID, TODAY))
        .thenReturn(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(DAILY_SCRUM_ID, ACTIVITY_ID);
    when(dailyScrumRepository.save(any(DailyScrum.class))).thenAnswer(i -> i.getArgument(0));
    when(activityRepository.save(any(Activity.class))).thenAnswer(i -> i.getArgument(0));
  }

  private DailyScrum capturedSavedDailyScrum() {
    ArgumentCaptor<DailyScrum> captor = ArgumentCaptor.forClass(DailyScrum.class);
    verify(dailyScrumRepository).save(captor.capture());
    return captor.getValue();
  }

  private Activity capturedSavedActivity() {
    ArgumentCaptor<Activity> captor = ArgumentCaptor.forClass(Activity.class);
    verify(activityRepository).save(captor.capture());
    return captor.getValue();
  }

  private List<Object> capturedEvents() {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher, times(2)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  private void assertRejectedAsInvalid(RecordDailyScrumCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verify(dailyScrumRepository, never()).save(any());
    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("デイリースクラムを記録したとき、入力内容・記録者・Clockの当日・Clock由来の日時で保存し、採番したIDを返す")
  void shouldRecordDailyScrum() {
    givenRecordable();

    SnowflakeId id = service.execute(validCommand().build());

    assertThat(id).isEqualTo(DAILY_SCRUM_ID);
    DailyScrum saved = capturedSavedDailyScrum();
    assertThat(saved.getId()).isEqualTo(DAILY_SCRUM_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getTeamMemberId()).isEqualTo(ACTOR_ID);
    assertThat(saved.getScrumDate()).isEqualTo(TODAY);
    assertThat(saved.getYesterdayWork()).isEqualTo("ログインAPIを実装した");
    assertThat(saved.getTodayWork()).isEqualTo("ログイン画面を実装する");
    assertThat(saved.getBlockers()).isEqualTo("テスト環境が不安定");
    assertThat(saved.getGoalStatus()).isEqualTo("Sprint Goal の達成見込みは順調");
    assertThat(saved.getPlanAdjustment()).isEqualTo("画面の実装を優先し、帳票は次の日に回す");
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("任意項目（昨日の作業・今日の予定・障害・計画調整）を省略したとき、nullのまま記録できる")
  void shouldRecordWithOnlyGoalStatus() {
    givenRecordable();

    service.execute(
        RecordDailyScrumCommand.builder()
            .sprintId(SPRINT_ID)
            .goalStatus("順調")
            .actorEmployeeId(ACTOR_ID)
            .build());

    DailyScrum saved = capturedSavedDailyScrum();
    assertThat(saved.getGoalStatus()).isEqualTo("順調");
    assertThat(saved.getYesterdayWork()).isNull();
    assertThat(saved.getTodayWork()).isNull();
    assertThat(saved.getBlockers()).isNull();
    assertThat(saved.getPlanAdjustment()).isNull();
  }

  @Test
  @DisplayName("デイリースクラムを記録したとき、デイリースクラム記録のアクティビティを記録する")
  void shouldRecordActivity() {
    givenRecordable();

    service.execute(validCommand().build());

    Activity activity = capturedSavedActivity();
    assertThat(activity.getId()).isEqualTo(ACTIVITY_ID);
    assertThat(activity.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.DAILY_SCRUM_RECORDED);
    assertThat(activity.getDescription()).isEqualTo("デイリースクラムを記録: 2026-12-09");
    assertThat(activity.getTargetItemId()).isNull();
    assertThat(activity.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("デイリースクラムを記録したとき、DailyScrumRecorded、ActivityRecordedの順にイベントを発行する")
  void shouldPublishEvents() {
    givenRecordable();

    service.execute(validCommand().build());

    List<Object> events = capturedEvents();
    assertThat(events.get(0)).isInstanceOf(DailyScrumRecorded.class);
    DailyScrumRecorded recorded = (DailyScrumRecorded) events.get(0);
    assertThat(recorded.dailyScrumId()).isEqualTo(DAILY_SCRUM_ID);
    assertThat(recorded.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(recorded.scrumDate()).isEqualTo(TODAY);
    assertThat(recorded.yesterdayWork()).isEqualTo("ログインAPIを実装した");
    assertThat(recorded.todayWork()).isEqualTo("ログイン画面を実装する");
    assertThat(recorded.blockers()).isEqualTo("テスト環境が不安定");
    assertThat(recorded.goalStatus()).isEqualTo("Sprint Goal の達成見込みは順調");
    assertThat(recorded.planAdjustment()).isEqualTo("画面の実装を優先し、帳票は次の日に回す");
    assertThat(recorded.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(recorded.occurredAt()).isEqualTo(FIXED_TIME);
    assertThat(events.get(1)).isInstanceOf(ActivityRecorded.class);
    ActivityRecorded activityRecorded = (ActivityRecorded) events.get(1);
    assertThat(activityRecorded.activityId()).isEqualTo(ACTIVITY_ID);
    assertThat(activityRecorded.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(activityRecorded.activityType()).isEqualTo(ActivityType.DAILY_SCRUM_RECORDED);
    assertThat(activityRecorded.actorId()).isEqualTo(ACTOR_ID);
    assertThat(activityRecorded.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("最大文字数は、状況・障害・計画調整が1000文字、昨日の作業・今日の予定が2000文字である（UC-SP-016 制約2ほか）")
  void shouldDefineMaxLengths() {
    assertThat(DailyScrum.GOAL_STATUS_MAX_LENGTH).isEqualTo(1000);
    assertThat(DailyScrum.BLOCKERS_MAX_LENGTH).isEqualTo(1000);
    assertThat(DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH).isEqualTo(1000);
    assertThat(DailyScrum.YESTERDAY_WORK_MAX_LENGTH).isEqualTo(2000);
    assertThat(DailyScrum.TODAY_WORK_MAX_LENGTH).isEqualTo(2000);
  }

  @Test
  @DisplayName("各項目が最大文字数ちょうどのとき、記録できる")
  void shouldAcceptMaxLength() {
    givenRecordable();

    service.execute(
        validCommand()
            .goalStatus("a".repeat(DailyScrum.GOAL_STATUS_MAX_LENGTH))
            .blockers("b".repeat(DailyScrum.BLOCKERS_MAX_LENGTH))
            .planAdjustment("c".repeat(DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH))
            .yesterdayWork("d".repeat(DailyScrum.YESTERDAY_WORK_MAX_LENGTH))
            .todayWork("e".repeat(DailyScrum.TODAY_WORK_MAX_LENGTH))
            .build());

    DailyScrum saved = capturedSavedDailyScrum();
    assertThat(saved.getGoalStatus()).hasSize(DailyScrum.GOAL_STATUS_MAX_LENGTH);
    assertThat(saved.getBlockers()).hasSize(DailyScrum.BLOCKERS_MAX_LENGTH);
    assertThat(saved.getPlanAdjustment()).hasSize(DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH);
    assertThat(saved.getYesterdayWork()).hasSize(DailyScrum.YESTERDAY_WORK_MAX_LENGTH);
    assertThat(saved.getTodayWork()).hasSize(DailyScrum.TODAY_WORK_MAX_LENGTH);
  }

  @Test
  @DisplayName("状況が最大文字数を超えるとき、IllegalArgumentExceptionとなり記録しない（UC-SP-016 制約2）")
  void shouldRejectTooLongGoalStatus() {
    assertRejectedAsInvalid(
        validCommand().goalStatus("a".repeat(DailyScrum.GOAL_STATUS_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("任意項目が最大文字数を超えるとき、IllegalArgumentExceptionとなり記録しない")
  void shouldRejectTooLongOptionalText() {
    assertRejectedAsInvalid(
        validCommand().blockers("b".repeat(DailyScrum.BLOCKERS_MAX_LENGTH + 1)).build());
    assertRejectedAsInvalid(
        validCommand()
            .planAdjustment("c".repeat(DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH + 1))
            .build());
    assertRejectedAsInvalid(
        validCommand()
            .yesterdayWork("d".repeat(DailyScrum.YESTERDAY_WORK_MAX_LENGTH + 1))
            .build());
    assertRejectedAsInvalid(
        validCommand().todayWork("e".repeat(DailyScrum.TODAY_WORK_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("状況が未入力または空白のみのとき、IllegalArgumentExceptionとなり記録しない（UC-SP-016 代替フロー3a・制約1）")
  void shouldRejectMissingGoalStatus() {
    assertRejectedAsInvalid(validCommand().goalStatus(null).build());
    assertRejectedAsInvalid(validCommand().goalStatus("").build());
    assertRejectedAsInvalid(validCommand().goalStatus(" ").build());
    assertRejectedAsInvalid(validCommand().goalStatus("　 ").build());
  }

  @Test
  @DisplayName("スプリントIDまたは記録者が未指定のとき、IllegalArgumentExceptionとなり記録しない")
  void shouldRejectMissingIds() {
    assertRejectedAsInvalid(validCommand().sprintId(null).build());
    assertRejectedAsInvalid(validCommand().actorEmployeeId(null).build());
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり記録もイベント発行もしない")
  void shouldThrowNotFoundWhenSprintMissing() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");
    verify(dailyScrumRepository, never()).save(any());
    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなり記録しない")
  void shouldThrowNotFoundWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(LocalDateTime.of(2026, 12, 5, 9, 0))));

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verify(dailyScrumRepository, never()).save(any());
    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("同じスプリントに当日の記録が既にあるとき、IllegalStateExceptionとなり記録もイベント発行もしない")
  void shouldRejectDuplicateDate() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(dailyScrumRepository.existsBySprintIdAndScrumDateAndDeletedAtIsNull(SPRINT_ID, TODAY))
        .thenReturn(true);

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("2026-12-09");
    verify(dailyScrumRepository, never()).save(any());
    verifyNoInteractions(activityRepository, eventPublisher);
  }
}
