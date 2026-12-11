package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.TaskAssignmentRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.agiloom.sprintExecution.spi.TaskType;
import undecided.agiloom.sprintExecution.spi.UrgentTaskUpdated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Urgentタスク更新コマンドサービスの単体テスト（UC-SP-021）")
class UpdateUrgentTaskCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId EMPLOYEE_A = SnowflakeId.of(8101L);
  private static final SnowflakeId EMPLOYEE_B = SnowflakeId.of(8102L);
  private static final SnowflakeId EMPLOYEE_C = SnowflakeId.of(8103L);
  private static final SnowflakeId ASSIGNMENT_A = SnowflakeId.of(9101L);
  private static final SnowflakeId ASSIGNMENT_B = SnowflakeId.of(9102L);
  private static final SnowflakeId NEW_ASSIGNMENT_ID = SnowflakeId.of(9201L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 11, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private TaskRepository taskRepository;
  @Mock private TaskAssignmentRepository taskAssignmentRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;
  @Captor private ArgumentCaptor<Iterable<TaskAssignment>> saveAllCaptor;
  @Captor private ArgumentCaptor<Iterable<TaskAssignment>> deleteAllCaptor;

  private UpdateUrgentTaskCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateUrgentTaskCommandService(
            sprintRepository,
            taskRepository,
            taskAssignmentRepository,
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

  /** 登録日時 CREATED_AT の Urgent タスク（未着手）。 */
  private static Task todoTask() {
    return Task.registerUrgent(TASK_ID, SPRINT_ID, "本番障害の対応", null, CREATED_AT);
  }

  /** 登録日時 CREATED_AT で作業中にした Urgent タスク。 */
  private static Task inProgressTask() {
    Task task = todoTask();
    task.update(TaskStatus.IN_PROGRESS, null, CREATED_AT);
    return task;
  }

  private static TaskAssignment assignment(SnowflakeId id, SnowflakeId employeeId) {
    return TaskAssignment.assign(id, TASK_ID, employeeId, CREATED_AT);
  }

  private UpdateUrgentTaskCommand.UpdateUrgentTaskCommandBuilder validCommand() {
    return UpdateUrgentTaskCommand.builder()
        .sprintId(SPRINT_ID)
        .taskId(TASK_ID)
        .status(TaskStatus.IN_PROGRESS)
        .assigneeIds(List.of())
        .priority(null)
        .actorEmployeeId(ACTOR_ID);
  }

  private void givenSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
  }

  private void givenUpdatable(Task task, List<TaskAssignment> existing) {
    givenSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
    when(taskRepository.save(any(Task.class))).thenAnswer(i -> i.getArgument(0));
    when(taskAssignmentRepository.findByTaskId(TASK_ID)).thenReturn(existing);
  }

  private Task capturedSavedTask() {
    ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
    verify(taskRepository).save(captor.capture());
    return captor.getValue();
  }

  /** saveAll に渡された担当割り当てをすべて集める（呼ばれていなければ空）。 */
  private List<TaskAssignment> savedAssignments() {
    verify(taskAssignmentRepository, atLeast(0)).saveAll(saveAllCaptor.capture());
    return flatten(saveAllCaptor.getAllValues());
  }

  /** deleteAll に渡された担当割り当てをすべて集める（呼ばれていなければ空）。 */
  private List<TaskAssignment> deletedAssignments() {
    verify(taskAssignmentRepository, atLeast(0)).deleteAll(deleteAllCaptor.capture());
    return flatten(deleteAllCaptor.getAllValues());
  }

  private static List<TaskAssignment> flatten(List<Iterable<TaskAssignment>> calls) {
    List<TaskAssignment> all = new ArrayList<>();
    calls.forEach(values -> values.forEach(all::add));
    return all;
  }

  private UrgentTaskUpdated capturedEvent() {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getAllValues()).hasSize(1);
    assertThat(captor.getValue()).isInstanceOf(UrgentTaskUpdated.class);
    return (UrgentTaskUpdated) captor.getValue();
  }

  private void assertNothingChanged() {
    verify(taskRepository, never()).save(any(Task.class));
    verify(taskAssignmentRepository, never()).saveAll(any());
    verify(taskAssignmentRepository, never()).deleteAll(any());
    verify(taskAssignmentRepository, never()).save(any(TaskAssignment.class));
    verify(taskAssignmentRepository, never()).delete(any(TaskAssignment.class));
    verifyNoInteractions(eventPublisher);
  }

  private void assertRejectedAsInvalid(UpdateUrgentTaskCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(taskRepository, taskAssignmentRepository, eventPublisher);
  }

  private void assertTaskNotFound() {
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Task not found: 7001");
    assertNothingChanged();
  }

  // ---- 正常系：状態・優先順位 ----

  @Test
  @DisplayName("未着手のタスクを作業中に更新したとき、状態・優先順位・Clock由来の更新日時で保存し、タスクIDを返す")
  void shouldUpdateStatusAndPriority() {
    Task task = todoTask();
    givenUpdatable(task, List.of());

    SnowflakeId id = service.execute(validCommand().priority(2).build());

    assertThat(id).isEqualTo(TASK_ID);
    Task saved = capturedSavedTask();
    assertThat(saved.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(saved.getPriority()).isEqualTo(2);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(saved.getCompletedAt()).isNull();
  }

  @Test
  @DisplayName("作業中のタスクを完了に更新したとき、完了日時にClock由来の日時が記録される")
  void shouldRecordCompletedAt() {
    givenUpdatable(inProgressTask(), List.of());

    service.execute(validCommand().status(TaskStatus.DONE).build());

    Task saved = capturedSavedTask();
    assertThat(saved.getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(saved.getCompletedAt()).isEqualTo(FIXED_TIME);
    assertThat(capturedEvent().completedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("現在と同じ状態を指定したとき、遷移なしとして優先順位だけを更新できる")
  void shouldUpdatePriorityWithSameStatus() {
    givenUpdatable(todoTask(), List.of());

    service.execute(validCommand().status(TaskStatus.TODO).priority(1).build());

    Task saved = capturedSavedTask();
    assertThat(saved.getStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(saved.getPriority()).isEqualTo(1);
    UrgentTaskUpdated event = capturedEvent();
    assertThat(event.oldStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(event.newStatus()).isEqualTo(TaskStatus.TODO);
  }

  @Test
  @DisplayName("優先順位が最小値ちょうどのとき更新でき、省略（null）のとき設定済みの優先順位がクリアされる")
  void shouldAcceptPriorityMinAndClearWithNull() {
    Task task = inProgressTask();
    task.update(TaskStatus.IN_PROGRESS, 5, CREATED_AT);
    givenUpdatable(task, List.of());

    service.execute(validCommand().priority(Task.PRIORITY_MIN).build());
    assertThat(task.getPriority()).isEqualTo(Task.PRIORITY_MIN);

    service.execute(validCommand().priority(null).build());
    assertThat(task.getPriority()).isNull();
  }

  // ---- 正常系：担当者 ----

  @Test
  @DisplayName("担当者[A,B]を[B,C]に更新したとき、Aだけを削除しCだけを追加し、Bの割り当ては触らない")
  void shouldReplaceAssigneesByDifference() {
    TaskAssignment assignmentA = assignment(ASSIGNMENT_A, EMPLOYEE_A);
    TaskAssignment assignmentB = assignment(ASSIGNMENT_B, EMPLOYEE_B);
    givenUpdatable(inProgressTask(), List.of(assignmentA, assignmentB));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ASSIGNMENT_ID);

    service.execute(validCommand().assigneeIds(List.of(EMPLOYEE_B, EMPLOYEE_C)).build());

    assertThat(deletedAssignments()).containsExactly(assignmentA);
    List<TaskAssignment> saved = savedAssignments();
    assertThat(saved).hasSize(1);
    TaskAssignment added = saved.get(0);
    assertThat(added.getId()).isEqualTo(NEW_ASSIGNMENT_ID);
    assertThat(added.getTaskId()).isEqualTo(TASK_ID);
    assertThat(added.getEmployeeId()).isEqualTo(EMPLOYEE_C);
    assertThat(added.getAssignedAt()).isEqualTo(FIXED_TIME);
    assertThat(assignmentB.getAssignedAt()).isEqualTo(CREATED_AT);
    assertThat(capturedEvent().assigneeIds()).containsExactly(EMPLOYEE_B, EMPLOYEE_C);
  }

  @Test
  @DisplayName("担当者IDが重複して指定されたとき、1件にまとめて割り当てる")
  void shouldDeduplicateAssignees() {
    givenUpdatable(todoTask(), List.of());
    when(snowflakeIdGenerator.nextIdValue())
        .thenReturn(SnowflakeId.of(9301L), SnowflakeId.of(9302L));

    service.execute(
        validCommand().assigneeIds(List.of(EMPLOYEE_A, EMPLOYEE_B, EMPLOYEE_A)).build());

    assertThat(savedAssignments())
        .extracting(TaskAssignment::getEmployeeId)
        .containsExactly(EMPLOYEE_A, EMPLOYEE_B);
    assertThat(capturedEvent().assigneeIds()).containsExactly(EMPLOYEE_A, EMPLOYEE_B);
  }

  @Test
  @DisplayName("担当者を省略（null）したとき、既存の割り当てをすべて削除し担当者なしにする")
  void shouldRemoveAllAssigneesWhenOmitted() {
    TaskAssignment assignmentA = assignment(ASSIGNMENT_A, EMPLOYEE_A);
    TaskAssignment assignmentB = assignment(ASSIGNMENT_B, EMPLOYEE_B);
    givenUpdatable(inProgressTask(), List.of(assignmentA, assignmentB));

    service.execute(validCommand().assigneeIds(null).build());

    assertThat(deletedAssignments()).containsExactlyInAnyOrder(assignmentA, assignmentB);
    assertThat(savedAssignments()).isEmpty();
    assertThat(capturedEvent().assigneeIds()).isEmpty();
  }

  @Test
  @DisplayName("担当者を空で指定したとき、既存の割り当てをすべて削除し担当者なしにする")
  void shouldRemoveAllAssigneesWhenEmpty() {
    TaskAssignment assignmentA = assignment(ASSIGNMENT_A, EMPLOYEE_A);
    givenUpdatable(inProgressTask(), List.of(assignmentA));

    service.execute(validCommand().assigneeIds(List.of()).build());

    assertThat(deletedAssignments()).containsExactly(assignmentA);
    assertThat(savedAssignments()).isEmpty();
  }

  // ---- イベント ----

  @Test
  @DisplayName("更新したとき、タスクの保存の後にUrgentTaskUpdatedを1回だけ発行し、更新前後の状態と更新内容を含む")
  void shouldPublishEventAfterSave() {
    givenUpdatable(inProgressTask(), List.of());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ASSIGNMENT_ID);

    service.execute(
        validCommand()
            .status(TaskStatus.DONE)
            .assigneeIds(List.of(EMPLOYEE_A))
            .priority(3)
            .build());

    InOrder order = inOrder(taskRepository, eventPublisher);
    order.verify(taskRepository).save(any(Task.class));
    order.verify(eventPublisher).publishEvent(any(Object.class));
    UrgentTaskUpdated event = capturedEvent();
    assertThat(event.taskId()).isEqualTo(TASK_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.oldStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(event.newStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(event.assigneeIds()).containsExactly(EMPLOYEE_A);
    assertThat(event.priority()).isEqualTo(3);
    assertThat(event.completedAt()).isEqualTo(FIXED_TIME);
    assertThat(event.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  // ---- 無効な状態遷移（409 の元） ----

  @Test
  @DisplayName("未着手から完了へ更新しようとしたとき、IllegalStateExceptionとなり何も保存・削除・発行しない")
  void shouldRejectInvalidTransition() {
    Task task = todoTask();
    givenSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

    assertThatThrownBy(
            () ->
                service.execute(
                    validCommand()
                        .status(TaskStatus.DONE)
                        .assigneeIds(List.of(EMPLOYEE_A))
                        .priority(1)
                        .build()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(task.getStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(task.getPriority()).isNull();
    assertThat(task.getCompletedAt()).isNull();
    assertNothingChanged();
  }

  // ---- 入力不正（400 の元） ----

  @Test
  @DisplayName("優先順位が最小値未満（0・負数）のとき、IllegalArgumentExceptionとなり何も保存・発行しない")
  void shouldRejectPriorityBelowMin() {
    assertRejectedAsInvalid(validCommand().priority(Task.PRIORITY_MIN - 1).build());
    assertRejectedAsInvalid(validCommand().priority(-1).build());
  }

  @Test
  @DisplayName("スプリントID・タスクID・状態・操作者のいずれかが未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingRequired() {
    assertRejectedAsInvalid(validCommand().sprintId(null).build());
    assertRejectedAsInvalid(validCommand().taskId(null).build());
    assertRejectedAsInvalid(validCommand().status(null).build());
    assertRejectedAsInvalid(validCommand().actorEmployeeId(null).build());
  }

  // ---- 対象が存在しない（404 の元） ----

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Sprint not found: 1001");
    assertNothingChanged();
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(LocalDateTime.of(2026, 12, 5, 9, 0))));

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingChanged();
  }

  @Test
  @DisplayName("タスクが存在しないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenTaskMissing() {
    givenSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.empty());

    assertTaskNotFound();
  }

  @Test
  @DisplayName("タスクが論理削除済みのとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenTaskDeleted() {
    Task task = todoTask();
    ReflectionTestUtils.setField(task, "deletedAt", LocalDateTime.of(2026, 12, 5, 9, 0));
    givenSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

    assertTaskNotFound();
  }

  @Test
  @DisplayName("タスクが別のスプリントに所属するとき、EntityNotFoundExceptionとなり更新できない")
  void shouldThrowNotFoundWhenTaskInOtherSprint() {
    Task task =
        Task.registerUrgent(TASK_ID, OTHER_SPRINT_ID, "別スプリントのタスク", null, CREATED_AT);
    givenSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

    assertTaskNotFound();
    assertThat(task.getStatus()).isEqualTo(TaskStatus.TODO);
  }

  @Test
  @DisplayName("タスクの種類がURGENTでないとき、EntityNotFoundExceptionとなりUrgentタスクとして更新できない")
  void shouldThrowNotFoundWhenTaskNotUrgent() {
    Task task = todoTask();
    ReflectionTestUtils.setField(task, "taskType", TaskType.STORY);
    givenSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

    assertTaskNotFound();
    assertThat(task.getStatus()).isEqualTo(TaskStatus.TODO);
  }
}
