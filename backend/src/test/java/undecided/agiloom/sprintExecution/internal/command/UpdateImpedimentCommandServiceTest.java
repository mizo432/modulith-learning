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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.ImpedimentUpdated;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("障害更新コマンドサービスの単体テスト（UC-SP-010）")
class UpdateImpedimentCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId IMPEDIMENT_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ASSIGNEE_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId NEW_ASSIGNEE_ID = SnowflakeId.of(8003L);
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

  private UpdateImpedimentCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateImpedimentCommandService(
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

  private Impediment impediment(
      SnowflakeId sprintId, ImpedimentStatus status, @Nullable LocalDateTime deletedAt) {
    return Impediment.builder()
        .id(IMPEDIMENT_ID)
        .sprintId(sprintId)
        .title("テスト環境がダウンしている")
        .description("テストサーバーが起動しない")
        .impact("全テストが実行できない")
        .assigneeId(ASSIGNEE_ID)
        .status(status)
        .version(0L)
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private UpdateImpedimentCommand.UpdateImpedimentCommandBuilder command(ImpedimentStatus status) {
    return UpdateImpedimentCommand.builder()
        .sprintId(SPRINT_ID)
        .impedimentId(IMPEDIMENT_ID)
        .status(status)
        .assigneeId(NEW_ASSIGNEE_ID)
        .actorEmployeeId(ACTOR_ID);
  }

  private void givenUpdatable(ImpedimentStatus current) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findById(IMPEDIMENT_ID))
        .thenReturn(Optional.of(impediment(SPRINT_ID, current, null)));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(ACTIVITY_ID);
    when(impedimentRepository.save(any(Impediment.class))).thenAnswer(i -> i.getArgument(0));
    when(activityRepository.save(any(Activity.class))).thenAnswer(i -> i.getArgument(0));
  }

  private void givenFound(ImpedimentStatus current) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findById(IMPEDIMENT_ID))
        .thenReturn(Optional.of(impediment(SPRINT_ID, current, null)));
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

  private void assertNothingWritten() {
    verify(impedimentRepository, times(0)).save(any());
    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("NEWの障害を対応中にしたとき、状態・担当・Clock由来の更新日時で保存され、IDを返す")
  void shouldStartWorkingOn() {
    givenUpdatable(ImpedimentStatus.NEW);

    SnowflakeId id = service.execute(command(ImpedimentStatus.IN_PROGRESS).build());

    assertThat(id).isEqualTo(IMPEDIMENT_ID);
    Impediment saved = capturedSavedImpediment();
    assertThat(saved.getStatus()).isEqualTo(ImpedimentStatus.IN_PROGRESS);
    assertThat(saved.getAssigneeId()).isEqualTo(NEW_ASSIGNEE_ID);
    assertThat(saved.getResolvedAt()).isNull();
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(saved.getTitle()).isEqualTo("テスト環境がダウンしている");
  }

  @Test
  @DisplayName("対応中の障害を解消済みにしたとき、解消日時がClock由来の日時で設定される")
  void shouldResolve() {
    givenUpdatable(ImpedimentStatus.IN_PROGRESS);

    service.execute(command(ImpedimentStatus.RESOLVED).build());

    Impediment saved = capturedSavedImpediment();
    assertThat(saved.getStatus()).isEqualTo(ImpedimentStatus.RESOLVED);
    assertThat(saved.getResolvedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("状態を変えず担当を外したとき、状態はそのままで担当者なしで保存される")
  void shouldUnassignWithoutStatusChange() {
    givenUpdatable(ImpedimentStatus.NEW);

    service.execute(command(ImpedimentStatus.NEW).assigneeId(null).build());

    Impediment saved = capturedSavedImpediment();
    assertThat(saved.getStatus()).isEqualTo(ImpedimentStatus.NEW);
    assertThat(saved.getAssigneeId()).isNull();
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("障害を更新したとき、障害更新のアクティビティが操作者で記録される")
  void shouldRecordUpdatedActivity() {
    givenUpdatable(ImpedimentStatus.NEW);

    service.execute(command(ImpedimentStatus.IN_PROGRESS).build());

    Activity activity = capturedSavedActivity();
    assertThat(activity.getId()).isEqualTo(ACTIVITY_ID);
    assertThat(activity.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.IMPEDIMENT_UPDATED);
    assertThat(activity.getDescription()).isEqualTo("障害を更新: テスト環境がダウンしている");
    assertThat(activity.getTargetItemId()).isNull();
    assertThat(activity.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("障害を解消済みにしたとき、障害解消のアクティビティが記録される")
  void shouldRecordResolvedActivity() {
    givenUpdatable(ImpedimentStatus.IN_PROGRESS);

    service.execute(command(ImpedimentStatus.RESOLVED).build());

    Activity activity = capturedSavedActivity();
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.IMPEDIMENT_RESOLVED);
    assertThat(activity.getDescription()).isEqualTo("障害を解消: テスト環境がダウンしている");
  }

  @Test
  @DisplayName("障害を更新したとき、ImpedimentUpdated・ActivityRecordedの順にイベントが発行される")
  void shouldPublishEvents() {
    givenUpdatable(ImpedimentStatus.IN_PROGRESS);

    service.execute(command(ImpedimentStatus.RESOLVED).build());

    List<Object> events = capturedEvents();
    assertThat(events.get(0))
        .isEqualTo(
            new ImpedimentUpdated(
                IMPEDIMENT_ID,
                SPRINT_ID,
                ImpedimentStatus.RESOLVED,
                NEW_ASSIGNEE_ID,
                FIXED_TIME,
                ACTOR_ID,
                FIXED_TIME));
    assertThat(events.get(1))
        .isEqualTo(
            new ActivityRecorded(
                ACTIVITY_ID,
                SPRINT_ID,
                ACTOR_ID,
                ActivityType.IMPEDIMENT_RESOLVED,
                "障害を解消: テスト環境がダウンしている",
                null,
                FIXED_TIME));
  }

  @ParameterizedTest(name = "{0} → {1}")
  @CsvSource({"NEW, RESOLVED", "IN_PROGRESS, NEW", "RESOLVED, RESOLVED", "RESOLVED, IN_PROGRESS"})
  @DisplayName("許可されない状態遷移のとき、IllegalStateExceptionとなり何も保存・発行されない")
  void shouldRejectIllegalTransition(ImpedimentStatus current, ImpedimentStatus requested) {
    givenFound(current);

    assertThatThrownBy(() -> service.execute(command(requested).build()))
        .isInstanceOf(IllegalStateException.class);
    assertNothingWritten();
  }

  @Test
  @DisplayName("解消状況・操作者・ID が未指定のとき、IllegalArgumentExceptionとなり何も保存されない")
  void shouldRejectMissingRequired() {
    assertThatThrownBy(() -> service.execute(command(ImpedimentStatus.NEW).status(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> service.execute(command(ImpedimentStatus.NEW).actorEmployeeId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(command(ImpedimentStatus.NEW).sprintId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> service.execute(command(ImpedimentStatus.NEW).impedimentId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(sprintRepository, impedimentRepository, activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが存在しない・論理削除済みのとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenSprintMissing() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.empty(), Optional.of(sprint(CREATED_AT)));

    assertThatThrownBy(() -> service.execute(command(ImpedimentStatus.IN_PROGRESS).build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found");
    assertThatThrownBy(() -> service.execute(command(ImpedimentStatus.IN_PROGRESS).build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found");
    assertNothingWritten();
  }

  @Test
  @DisplayName("障害が存在しない・論理削除済み・別スプリントのとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenImpedimentMissing() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findById(IMPEDIMENT_ID))
        .thenReturn(
            Optional.empty(),
            Optional.of(impediment(SPRINT_ID, ImpedimentStatus.NEW, CREATED_AT)),
            Optional.of(impediment(OTHER_SPRINT_ID, ImpedimentStatus.NEW, null)));

    for (int i = 0; i < 3; i++) {
      assertThatThrownBy(() -> service.execute(command(ImpedimentStatus.IN_PROGRESS).build()))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessageContaining("Impediment not found");
    }
    assertNothingWritten();
  }
}
