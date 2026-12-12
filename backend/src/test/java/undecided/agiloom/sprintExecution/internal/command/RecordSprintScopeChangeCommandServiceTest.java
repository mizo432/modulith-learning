package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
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
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.SprintScopeChangeRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.ScopeChangeType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;
import undecided.agiloom.sprintExecution.spi.SprintScopeChangeRecorded;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Sprint Scope Change記録コマンドサービスの単体テスト（UC-SP-024）")
class RecordSprintScopeChangeCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId SCOPE_CHANGE_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PREVIOUS_CHANGE_ID = SnowflakeId.of(9000L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private TaskRepository taskRepository;
  @Mock private SprintScopeChangeRepository sprintScopeChangeRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RecordSprintScopeChangeCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new RecordSprintScopeChangeCommandService(
            sprintRepository,
            taskRepository,
            sprintScopeChangeRepository,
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

  private static Task urgentTask(SnowflakeId sprintId) {
    return Task.registerUrgent(TASK_ID, sprintId, "本番障害の対応", null, CREATED_AT);
  }

  private static SprintScopeChange previousChange(ScopeChangeType type) {
    return SprintScopeChange.record(
        PREVIOUS_CHANGE_ID, SPRINT_ID, TASK_ID, type, null, ACTOR_ID, CREATED_AT);
  }

  private RecordSprintScopeChangeCommand.RecordSprintScopeChangeCommandBuilder validCommand(
      ScopeChangeType type) {
    return RecordSprintScopeChangeCommand.builder()
        .sprintId(SPRINT_ID)
        .taskId(TASK_ID)
        .changeType(type)
        .reason("本番障害のため")
        .actorEmployeeId(ACTOR_ID);
  }

  private void givenTarget(Task task, @Nullable SprintScopeChange latest) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
    when(sprintScopeChangeRepository.findFirstByTaskIdOrderByChangedAtDescIdDesc(TASK_ID))
        .thenReturn(Optional.ofNullable(latest));
  }

  private void givenRecordable(@Nullable SprintScopeChange latest) {
    givenTarget(urgentTask(SPRINT_ID), latest);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(SCOPE_CHANGE_ID);
    when(sprintScopeChangeRepository.save(any(SprintScopeChange.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private SprintScopeChange capturedSaved() {
    ArgumentCaptor<SprintScopeChange> captor = ArgumentCaptor.forClass(SprintScopeChange.class);
    verify(sprintScopeChangeRepository).save(captor.capture());
    return captor.getValue();
  }

  private SprintScopeChangeRecorded capturedEvent() {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getAllValues()).hasSize(1);
    assertThat(captor.getValue()).isInstanceOf(SprintScopeChangeRecorded.class);
    return (SprintScopeChangeRecorded) captor.getValue();
  }

  private void assertNothingRecorded() {
    verify(sprintScopeChangeRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  private void assertRejectedAsInvalid(RecordSprintScopeChangeCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(sprintScopeChangeRepository, eventPublisher);
  }

  // ---- 記録（C-ADD / C-REMOVE / C-REASON / C-EVENT） ----

  @Test
  @DisplayName("記録のないUrgentタスクに追加を記録したとき、ADD・対象・記録者・理由・Clock由来の記録日時で保存し、採番したIDを返す")
  void shouldRecordAdd() {
    givenRecordable(null);

    SnowflakeId id = service.execute(validCommand(ScopeChangeType.ADD).build());

    assertThat(id).isEqualTo(SCOPE_CHANGE_ID);
    SprintScopeChange saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(SCOPE_CHANGE_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getTaskId()).isEqualTo(TASK_ID);
    assertThat(saved.getChangeType()).isEqualTo(ScopeChangeType.ADD);
    assertThat(saved.getReason()).isEqualTo("本番障害のため");
    assertThat(saved.getChangedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getChangedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("最新の記録が削除のタスクに追加を記録したとき、ADDで保存する（再追加）")
  void shouldRecordAddAfterRemove() {
    givenRecordable(previousChange(ScopeChangeType.REMOVE));

    service.execute(validCommand(ScopeChangeType.ADD).build());

    assertThat(capturedSaved().getChangeType()).isEqualTo(ScopeChangeType.ADD);
  }

  @Test
  @DisplayName("最新の記録が追加のタスクに削除を記録したとき、REMOVEで保存し、タスク自体は変更しない")
  void shouldRecordRemoveAfterAdd() {
    givenRecordable(previousChange(ScopeChangeType.ADD));

    service.execute(validCommand(ScopeChangeType.REMOVE).build());

    SprintScopeChange saved = capturedSaved();
    assertThat(saved.getChangeType()).isEqualTo(ScopeChangeType.REMOVE);
    assertThat(saved.getTaskId()).isEqualTo(TASK_ID);
    verify(taskRepository, never()).save(any());
    verify(taskRepository, never()).delete(any());
  }

  @Test
  @DisplayName("理由を省略したとき、理由nullで記録できる（理由は任意）")
  void shouldRecordWithoutReason() {
    givenRecordable(null);

    service.execute(validCommand(ScopeChangeType.ADD).reason(null).build());

    assertThat(capturedSaved().getReason()).isNull();
    assertThat(capturedEvent().reason()).isNull();
  }

  @Test
  @DisplayName("理由が最大文字数ちょうどのとき、記録できる")
  void shouldAcceptMaxLengthReason() {
    givenRecordable(null);

    service.execute(
        validCommand(ScopeChangeType.ADD)
            .reason("a".repeat(SprintScopeChange.REASON_MAX_LENGTH))
            .build());

    assertThat(capturedSaved().getReason()).hasSize(SprintScopeChange.REASON_MAX_LENGTH);
  }

  @Test
  @DisplayName("記録したとき、保存の後にSprintScopeChangeRecordedを1回だけ発行する")
  void shouldPublishEventAfterSave() {
    givenRecordable(null);

    service.execute(validCommand(ScopeChangeType.ADD).build());

    InOrder order = inOrder(sprintScopeChangeRepository, eventPublisher);
    order.verify(sprintScopeChangeRepository).save(any(SprintScopeChange.class));
    order.verify(eventPublisher).publishEvent(any(Object.class));
    SprintScopeChangeRecorded recorded = capturedEvent();
    assertThat(recorded.scopeChangeId()).isEqualTo(SCOPE_CHANGE_ID);
    assertThat(recorded.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(recorded.taskId()).isEqualTo(TASK_ID);
    assertThat(recorded.changeType()).isEqualTo(ScopeChangeType.ADD);
    assertThat(recorded.reason()).isEqualTo("本番障害のため");
    assertThat(recorded.changedBy()).isEqualTo(ACTOR_ID);
    assertThat(recorded.occurredAt()).isEqualTo(FIXED_TIME);
  }

  // ---- 状態不整合（C-409） ----

  @Test
  @DisplayName("最新の記録が追加のタスクに追加を記録したとき、IllegalStateExceptionとなり保存もイベント発行もしない")
  void shouldRejectAddAfterAdd() {
    givenTarget(urgentTask(SPRINT_ID), previousChange(ScopeChangeType.ADD));

    assertThatThrownBy(() -> service.execute(validCommand(ScopeChangeType.ADD).build()))
        .isInstanceOf(IllegalStateException.class);
    assertNothingRecorded();
  }

  @Test
  @DisplayName("記録のないタスクに削除を記録したとき、IllegalStateExceptionとなり保存もイベント発行もしない")
  void shouldRejectRemoveWithoutHistory() {
    givenTarget(urgentTask(SPRINT_ID), null);

    assertThatThrownBy(() -> service.execute(validCommand(ScopeChangeType.REMOVE).build()))
        .isInstanceOf(IllegalStateException.class);
    assertNothingRecorded();
  }

  @Test
  @DisplayName("最新の記録が削除のタスクに削除を記録したとき、IllegalStateExceptionとなり保存もイベント発行もしない")
  void shouldRejectRemoveAfterRemove() {
    givenTarget(urgentTask(SPRINT_ID), previousChange(ScopeChangeType.REMOVE));

    assertThatThrownBy(() -> service.execute(validCommand(ScopeChangeType.REMOVE).build()))
        .isInstanceOf(IllegalStateException.class);
    assertNothingRecorded();
  }

  // ---- 入力不正（C-400） ----

  @Test
  @DisplayName("理由が最大文字数を超えるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない")
  void shouldRejectTooLongReason() {
    assertRejectedAsInvalid(
        validCommand(ScopeChangeType.ADD)
            .reason("a".repeat(SprintScopeChange.REASON_MAX_LENGTH + 1))
            .build());
  }

  @Test
  @DisplayName("スプリントID・タスクID・変更種別・操作者のいずれかが未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingRequired() {
    assertRejectedAsInvalid(validCommand(ScopeChangeType.ADD).sprintId(null).build());
    assertRejectedAsInvalid(validCommand(ScopeChangeType.ADD).taskId(null).build());
    assertRejectedAsInvalid(validCommand(ScopeChangeType.ADD).changeType(null).build());
    assertRejectedAsInvalid(validCommand(ScopeChangeType.ADD).actorEmployeeId(null).build());
  }

  // ---- 対象なし（C-404） ----

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もしない")
  void shouldThrowNotFoundWhenSprintMissing() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand(ScopeChangeType.ADD).build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint not found: 1001");
    assertNothingRecorded();
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなり保存もイベント発行もしない")
  void shouldThrowNotFoundWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(LocalDateTime.of(2026, 12, 5, 9, 0))));

    assertThatThrownBy(() -> service.execute(validCommand(ScopeChangeType.ADD).build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingRecorded();
  }

  private void assertTaskNotFound(Optional<Task> found) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(taskRepository.findById(TASK_ID)).thenReturn(found);

    assertThatThrownBy(() -> service.execute(validCommand(ScopeChangeType.ADD).build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Task not found: 7001");
    assertNothingRecorded();
  }

  @Test
  @DisplayName("タスクが存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もしない")
  void shouldThrowNotFoundWhenTaskMissing() {
    assertTaskNotFound(Optional.empty());
  }

  @Test
  @DisplayName("タスクが別スプリントに所属するとき、EntityNotFoundExceptionとなり保存もイベント発行もしない")
  void shouldThrowNotFoundWhenTaskInOtherSprint() {
    assertTaskNotFound(Optional.of(urgentTask(OTHER_SPRINT_ID)));
  }

  @Test
  @DisplayName("タスクが論理削除済みのとき、EntityNotFoundExceptionとなり保存もイベント発行もしない")
  void shouldThrowNotFoundWhenTaskDeleted() {
    Task deleted = urgentTask(SPRINT_ID);
    ReflectionTestUtils.setField(deleted, "deletedAt", LocalDateTime.of(2026, 12, 10, 9, 0));

    assertTaskNotFound(Optional.of(deleted));
  }

  @Test
  @DisplayName("タスクの種類がURGENT以外のとき、EntityNotFoundExceptionとなり保存もイベント発行もしない")
  void shouldThrowNotFoundWhenTaskNotUrgent() {
    Task story = urgentTask(SPRINT_ID);
    ReflectionTestUtils.setField(story, "taskType", TaskType.STORY);

    assertTaskNotFound(Optional.of(story));
  }
}
