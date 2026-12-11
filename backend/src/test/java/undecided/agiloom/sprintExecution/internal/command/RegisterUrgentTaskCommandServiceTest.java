package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.agiloom.sprintExecution.spi.TaskType;
import undecided.agiloom.sprintExecution.spi.UrgentTaskRegistered;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Urgentタスク登録コマンドサービスの単体テスト（UC-SP-020）")
class RegisterUrgentTaskCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private TaskRepository taskRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RegisterUrgentTaskCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new RegisterUrgentTaskCommandService(
            sprintRepository, taskRepository, snowflakeIdGenerator, eventPublisher, FIXED_CLOCK);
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

  private RegisterUrgentTaskCommand.RegisterUrgentTaskCommandBuilder validCommand() {
    return RegisterUrgentTaskCommand.builder()
        .sprintId(SPRINT_ID)
        .title("本番障害の対応")
        .description("決済APIが500を返す")
        .actorEmployeeId(ACTOR_ID);
  }

  private void givenRegistrable() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(TASK_ID);
    when(taskRepository.save(any(Task.class))).thenAnswer(i -> i.getArgument(0));
  }

  private Task capturedSavedTask() {
    ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
    verify(taskRepository).save(captor.capture());
    return captor.getValue();
  }

  private UrgentTaskRegistered capturedEvent() {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getAllValues()).hasSize(1);
    assertThat(captor.getValue()).isInstanceOf(UrgentTaskRegistered.class);
    return (UrgentTaskRegistered) captor.getValue();
  }

  private void assertRejectedAsInvalid(RegisterUrgentTaskCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(taskRepository, eventPublisher);
  }

  @Test
  @DisplayName("Urgentタスクを登録したとき、種類URGENT・状態TODO・Clock由来の日時でSprintに直接保存され、採番したIDを返す")
  void shouldRegisterUrgentTask() {
    givenRegistrable();

    SnowflakeId id = service.execute(validCommand().build());

    assertThat(id).isEqualTo(TASK_ID);
    Task saved = capturedSavedTask();
    assertThat(saved.getId()).isEqualTo(TASK_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getTitle()).isEqualTo("本番障害の対応");
    assertThat(saved.getDescription()).isEqualTo("決済APIが500を返す");
    assertThat(saved.getTaskType()).isEqualTo(TaskType.URGENT);
    assertThat(saved.getStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("Urgentタスクを登録したとき、保存の後にUrgentTaskRegisteredを1回だけ発行する")
  void shouldPublishEventAfterSave() {
    givenRegistrable();

    service.execute(validCommand().build());

    InOrder order = inOrder(taskRepository, eventPublisher);
    order.verify(taskRepository).save(any(Task.class));
    order.verify(eventPublisher).publishEvent(any(Object.class));
    UrgentTaskRegistered registered = capturedEvent();
    assertThat(registered.taskId()).isEqualTo(TASK_ID);
    assertThat(registered.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(registered.title()).isEqualTo("本番障害の対応");
    assertThat(registered.description()).isEqualTo("決済APIが500を返す");
    assertThat(registered.registeredBy()).isEqualTo(ACTOR_ID);
    assertThat(registered.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("説明を省略したとき、説明なしで登録できる（説明は任意）")
  void shouldRegisterWithoutDescription() {
    givenRegistrable();

    service.execute(validCommand().description(null).build());

    assertThat(capturedSavedTask().getDescription()).isNull();
    assertThat(capturedEvent().description()).isNull();
  }

  @Test
  @DisplayName("タイトルと説明が最大文字数ちょうどのとき、登録できる")
  void shouldAcceptMaxLength() {
    givenRegistrable();

    service.execute(
        validCommand()
            .title("a".repeat(Task.TITLE_MAX_LENGTH))
            .description("b".repeat(Task.DESCRIPTION_MAX_LENGTH))
            .build());

    Task saved = capturedSavedTask();
    assertThat(saved.getTitle()).hasSize(Task.TITLE_MAX_LENGTH);
    assertThat(saved.getDescription()).hasSize(Task.DESCRIPTION_MAX_LENGTH);
  }

  @Test
  @DisplayName("タイトルが最大文字数を超えるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない")
  void shouldRejectTooLongTitle() {
    assertRejectedAsInvalid(validCommand().title("a".repeat(Task.TITLE_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("説明が最大文字数を超えるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない")
  void shouldRejectTooLongDescription() {
    assertRejectedAsInvalid(
        validCommand().description("b".repeat(Task.DESCRIPTION_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("タイトルが未入力・空・空白のみのとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingTitle() {
    assertRejectedAsInvalid(validCommand().title(null).build());
    assertRejectedAsInvalid(validCommand().title("").build());
    assertRejectedAsInvalid(validCommand().title(" ").build());
    assertRejectedAsInvalid(validCommand().title("　 ").build());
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
        .hasMessage("Sprint not found: 1001");
    verifyNoInteractions(taskRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなり保存もイベント発行もしない")
  void shouldThrowNotFoundWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(LocalDateTime.of(2026, 12, 5, 9, 0))));

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(taskRepository, eventPublisher);
  }
}
