package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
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
import undecided.agiloom.sprintExecution.internal.ImpedimentRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentRegistered;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("障害登録コマンドサービスの単体テスト（UC-SP-009）")
class RegisterImpedimentCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId IMPEDIMENT_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ASSIGNEE_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private ImpedimentRepository impedimentRepository;
  @Mock private ActivityRepository activityRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RegisterImpedimentCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new RegisterImpedimentCommandService(
            sprintRepository,
            impedimentRepository,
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

  private RegisterImpedimentCommand.RegisterImpedimentCommandBuilder validCommand() {
    return RegisterImpedimentCommand.builder()
        .sprintId(SPRINT_ID)
        .title("テスト環境がダウンしている")
        .description("テストサーバーが起動せず、テストが実行できない")
        .impact("全テストが実行できない")
        .assigneeId(ASSIGNEE_ID)
        .actorEmployeeId(ACTOR_ID);
  }

  private void givenRegistrable() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(IMPEDIMENT_ID, ACTIVITY_ID);
    when(impedimentRepository.save(any(Impediment.class))).thenAnswer(i -> i.getArgument(0));
    when(activityRepository.save(any(Activity.class))).thenAnswer(i -> i.getArgument(0));
  }

  private Impediment capturedSavedImpediment() {
    ArgumentCaptor<Impediment> captor = ArgumentCaptor.forClass(Impediment.class);
    verify(impedimentRepository).save(captor.capture());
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

  private void assertRejectedAsInvalid(RegisterImpedimentCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(impedimentRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("障害を登録したとき、入力内容・状態NEW・Clock由来の日時で保存され、採番したIDを返す")
  void shouldRegisterImpediment() {
    givenRegistrable();

    SnowflakeId id = service.execute(validCommand().build());

    assertThat(id).isEqualTo(IMPEDIMENT_ID);
    Impediment saved = capturedSavedImpediment();
    assertThat(saved.getId()).isEqualTo(IMPEDIMENT_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getTitle()).isEqualTo("テスト環境がダウンしている");
    assertThat(saved.getDescription()).isEqualTo("テストサーバーが起動せず、テストが実行できない");
    assertThat(saved.getImpact()).isEqualTo("全テストが実行できない");
    assertThat(saved.getAssigneeId()).isEqualTo(ASSIGNEE_ID);
    assertThat(saved.getStatus()).isEqualTo(ImpedimentStatus.NEW);
    assertThat(saved.getResolvedAt()).isNull();
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("障害を登録したとき、障害登録のアクティビティを記録する")
  void shouldRecordActivity() {
    givenRegistrable();

    service.execute(validCommand().build());

    Activity activity = capturedSavedActivity();
    assertThat(activity.getId()).isEqualTo(ACTIVITY_ID);
    assertThat(activity.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.IMPEDIMENT_ADDED);
    assertThat(activity.getDescription()).isEqualTo("障害を登録: テスト環境がダウンしている");
    assertThat(activity.getTargetItemId()).isNull();
    assertThat(activity.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("障害を登録したとき、ImpedimentRegistered、ActivityRecordedの順にイベントを発行する")
  void shouldPublishEvents() {
    givenRegistrable();

    service.execute(validCommand().build());

    List<Object> events = capturedEvents();
    assertThat(events.get(0)).isInstanceOf(ImpedimentRegistered.class);
    ImpedimentRegistered registered = (ImpedimentRegistered) events.get(0);
    assertThat(registered.impedimentId()).isEqualTo(IMPEDIMENT_ID);
    assertThat(registered.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(registered.title()).isEqualTo("テスト環境がダウンしている");
    assertThat(registered.description()).isEqualTo("テストサーバーが起動せず、テストが実行できない");
    assertThat(registered.impact()).isEqualTo("全テストが実行できない");
    assertThat(registered.assigneeId()).isEqualTo(ASSIGNEE_ID);
    assertThat(registered.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(registered.occurredAt()).isEqualTo(FIXED_TIME);
    assertThat(events.get(1)).isInstanceOf(ActivityRecorded.class);
    ActivityRecorded recorded = (ActivityRecorded) events.get(1);
    assertThat(recorded.activityId()).isEqualTo(ACTIVITY_ID);
    assertThat(recorded.activityType()).isEqualTo(ActivityType.IMPEDIMENT_ADDED);
    assertThat(recorded.actorId()).isEqualTo(ACTOR_ID);
    assertThat(recorded.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("担当を指定しないとき、担当者なしで登録できる")
  void shouldRegisterWithoutAssignee() {
    givenRegistrable();

    service.execute(validCommand().assigneeId(null).build());

    assertThat(capturedSavedImpediment().getAssigneeId()).isNull();
    ImpedimentRegistered registered = (ImpedimentRegistered) capturedEvents().get(0);
    assertThat(registered.assigneeId()).isNull();
  }

  @Test
  @DisplayName("各項目が最大文字数ちょうどのとき、登録できる")
  void shouldAcceptMaxLength() {
    givenRegistrable();

    service.execute(
        validCommand()
            .title("a".repeat(Impediment.TITLE_MAX_LENGTH))
            .description("b".repeat(Impediment.DESCRIPTION_MAX_LENGTH))
            .impact("c".repeat(Impediment.IMPACT_MAX_LENGTH))
            .build());

    Impediment saved = capturedSavedImpediment();
    assertThat(saved.getTitle()).hasSize(Impediment.TITLE_MAX_LENGTH);
    assertThat(saved.getDescription()).hasSize(Impediment.DESCRIPTION_MAX_LENGTH);
    assertThat(saved.getImpact()).hasSize(Impediment.IMPACT_MAX_LENGTH);
  }

  @Test
  @DisplayName("阻害要因（description）の最大長はUC-SP-009 制約2の1000文字である")
  void shouldLimitDescriptionTo1000() {
    assertThat(Impediment.DESCRIPTION_MAX_LENGTH).isEqualTo(1000);
    assertThat(Impediment.TITLE_MAX_LENGTH).isEqualTo(200);
    assertThat(Impediment.IMPACT_MAX_LENGTH).isEqualTo(1000);
  }

  @Test
  @DisplayName("タイトルが最大文字数を超えるとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectTooLongTitle() {
    assertRejectedAsInvalid(
        validCommand().title("a".repeat(Impediment.TITLE_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("阻害要因が最大文字数を超えるとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectTooLongDescription() {
    assertRejectedAsInvalid(
        validCommand().description("b".repeat(Impediment.DESCRIPTION_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("影響が最大文字数を超えるとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectTooLongImpact() {
    assertRejectedAsInvalid(
        validCommand().impact("c".repeat(Impediment.IMPACT_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("必須項目（タイトル・阻害要因・影響）が未入力または空白のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingRequiredText() {
    assertRejectedAsInvalid(validCommand().title(null).build());
    assertRejectedAsInvalid(validCommand().title(" ").build());
    assertRejectedAsInvalid(validCommand().description(null).build());
    assertRejectedAsInvalid(validCommand().description("　 ").build());
    assertRejectedAsInvalid(validCommand().impact(null).build());
    assertRejectedAsInvalid(validCommand().impact("").build());
  }

  @Test
  @DisplayName("スプリントIDまたは操作者が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingIds() {
    assertRejectedAsInvalid(validCommand().sprintId(null).build());
    assertRejectedAsInvalid(validCommand().actorEmployeeId(null).build());
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もしない")
  void shouldThrowNotFoundWhenSprintMissing() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");
    verifyNoInteractions(impedimentRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(LocalDateTime.of(2026, 12, 5, 9, 0))));

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(impedimentRepository, activityRepository, eventPublisher);
  }
}
