package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Collection;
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
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.TaskAssignmentRepository;
import undecided.agiloom.sprintExecution.internal.TaskRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.agiloom.sprintExecution.spi.TaskType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("TaskQueryServiceのテスト（UC-SP-022 Urgentタスクを参照する）")
class TaskQueryServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId SECOND_TASK_ID = SnowflakeId.of(7002L);
  private static final SnowflakeId EMPLOYEE_A = SnowflakeId.of(8101L);
  private static final SnowflakeId EMPLOYEE_B = SnowflakeId.of(8102L);
  private static final SnowflakeId EMPLOYEE_C = SnowflakeId.of(8103L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);

  @Mock private SprintRepository sprintRepository;
  @Mock private TaskRepository taskRepository;
  @Mock private TaskAssignmentRepository taskAssignmentRepository;

  private TaskQueryService service;

  @BeforeEach
  void setUp() {
    service = new TaskQueryService(sprintRepository, taskRepository, taskAssignmentRepository);
  }

  private static Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3001L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(NOW)
        .updatedAt(NOW)
        .deletedAt(deletedAt)
        .build();
  }

  private static Task urgentTask(SnowflakeId id, SnowflakeId sprintId) {
    return Task.registerUrgent(id, sprintId, "本番障害の対応", "決済APIが500を返す", NOW);
  }

  private static TaskAssignment assignment(long id, SnowflakeId taskId, SnowflakeId employeeId) {
    return TaskAssignment.assign(SnowflakeId.of(id), taskId, employeeId, NOW);
  }

  private void givenActiveSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
  }

  // ---- 一覧 ----

  @Test
  @DisplayName("一覧を取得したとき、リポジトリの順序のまま、各タスクに自分の担当割り当てだけを付けて返す")
  void shouldListUrgentTasksWithTheirOwnAssignments() {
    givenActiveSprint();
    Task first = urgentTask(TASK_ID, SPRINT_ID);
    Task second = urgentTask(SECOND_TASK_ID, SPRINT_ID);
    TaskAssignment firstA = assignment(9001L, TASK_ID, EMPLOYEE_A);
    TaskAssignment secondB = assignment(9002L, SECOND_TASK_ID, EMPLOYEE_B);
    TaskAssignment firstC = assignment(9003L, TASK_ID, EMPLOYEE_C);
    when(taskRepository.findActiveUrgentTasksBySprintId(SPRINT_ID))
        .thenReturn(List.of(first, second));
    when(taskAssignmentRepository.findByTaskIdIn(any()))
        .thenReturn(List.of(firstA, secondB, firstC));

    List<UrgentTaskView> result = service.findUrgentTasksBySprintId(SPRINT_ID);

    assertThat(result).extracting(UrgentTaskView::task).containsExactly(first, second);
    assertThat(result.get(0).assignments()).containsExactlyInAnyOrder(firstA, firstC);
    assertThat(result.get(1).assignments()).containsExactly(secondB);
  }

  @Test
  @DisplayName("一覧の担当割り当ては、一覧に含まれるタスクのIDだけを指定してまとめて取得する")
  @SuppressWarnings("unchecked")
  void shouldFetchAssignmentsForListedTaskIdsAtOnce() {
    givenActiveSprint();
    when(taskRepository.findActiveUrgentTasksBySprintId(SPRINT_ID))
        .thenReturn(List.of(urgentTask(TASK_ID, SPRINT_ID), urgentTask(SECOND_TASK_ID, SPRINT_ID)));
    when(taskAssignmentRepository.findByTaskIdIn(any())).thenReturn(List.of());

    service.findUrgentTasksBySprintId(SPRINT_ID);

    ArgumentCaptor<Collection<SnowflakeId>> captor = ArgumentCaptor.forClass(Collection.class);
    verify(taskAssignmentRepository).findByTaskIdIn(captor.capture());
    assertThat(captor.getValue()).containsExactlyInAnyOrder(TASK_ID, SECOND_TASK_ID);
  }

  @Test
  @DisplayName("担当者がいないタスクは、担当割り当てを空にして返す")
  void shouldReturnEmptyAssignmentsWhenUnassigned() {
    givenActiveSprint();
    Task task = urgentTask(TASK_ID, SPRINT_ID);
    when(taskRepository.findActiveUrgentTasksBySprintId(SPRINT_ID)).thenReturn(List.of(task));
    when(taskAssignmentRepository.findByTaskIdIn(any())).thenReturn(List.of());

    List<UrgentTaskView> result = service.findUrgentTasksBySprintId(SPRINT_ID);

    assertThat(result).hasSize(1);
    assertThat(result.get(0).task()).isSameAs(task);
    assertThat(result.get(0).assignments()).isEmpty();
  }

  @Test
  @DisplayName("スプリントにUrgentタスクが無いとき、空の一覧を返す")
  void shouldReturnEmptyListWhenNoUrgentTasks() {
    givenActiveSprint();
    when(taskRepository.findActiveUrgentTasksBySprintId(SPRINT_ID)).thenReturn(List.of());

    assertThat(service.findUrgentTasksBySprintId(SPRINT_ID)).isEmpty();
  }

  @Test
  @DisplayName("スプリントが存在しないとき、一覧取得はEntityNotFoundExceptionを投げ、タスクを読まない")
  void shouldThrowWhenSprintNotFoundOnList() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.findUrgentTasksBySprintId(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(taskRepository, taskAssignmentRepository);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、一覧取得はEntityNotFoundExceptionを投げ、タスクを読まない")
  void shouldThrowWhenSprintDeletedOnList() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(NOW)));

    assertThatThrownBy(() -> service.findUrgentTasksBySprintId(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(taskRepository, taskAssignmentRepository);
  }

  // ---- 詳細 ----

  @Test
  @DisplayName("スプリント内のUrgentタスクを指定したとき、タスクとその担当割り当てを返す")
  void shouldGetUrgentTaskWithAssignments() {
    givenActiveSprint();
    Task task = urgentTask(TASK_ID, SPRINT_ID);
    TaskAssignment a = assignment(9001L, TASK_ID, EMPLOYEE_A);
    TaskAssignment b = assignment(9002L, TASK_ID, EMPLOYEE_B);
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));
    when(taskAssignmentRepository.findByTaskId(TASK_ID)).thenReturn(List.of(a, b));

    UrgentTaskView result = service.getUrgentTask(SPRINT_ID, TASK_ID);

    assertThat(result.task()).isSameAs(task);
    assertThat(result.assignments()).containsExactly(a, b);
  }

  @Test
  @DisplayName("タスクが存在しないとき、詳細取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenTaskNotFound() {
    givenActiveSprint();
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getUrgentTask(SPRINT_ID, TASK_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Task not found: 7001");
  }

  @Test
  @DisplayName("タスクが論理削除済みのとき、詳細取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenTaskDeleted() {
    givenActiveSprint();
    Task deleted = urgentTask(TASK_ID, SPRINT_ID);
    ReflectionTestUtils.setField(deleted, "deletedAt", NOW.plusHours(1));
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(deleted));

    assertThatThrownBy(() -> service.getUrgentTask(SPRINT_ID, TASK_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Task not found: 7001");
  }

  @Test
  @DisplayName("タスクが別スプリントに所属するとき、詳細取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenTaskBelongsToOtherSprint() {
    givenActiveSprint();
    when(taskRepository.findById(TASK_ID))
        .thenReturn(Optional.of(urgentTask(TASK_ID, OTHER_SPRINT_ID)));

    assertThatThrownBy(() -> service.getUrgentTask(SPRINT_ID, TASK_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Task not found: 7001");
  }

  @Test
  @DisplayName("タスクの種類がURGENT以外のとき、詳細取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenTaskIsNotUrgent() {
    givenActiveSprint();
    Task story = urgentTask(TASK_ID, SPRINT_ID);
    ReflectionTestUtils.setField(story, "taskType", TaskType.STORY);
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(story));

    assertThatThrownBy(() -> service.getUrgentTask(SPRINT_ID, TASK_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Task not found: 7001");
  }

  @Test
  @DisplayName("スプリントが存在しないとき、詳細取得はEntityNotFoundExceptionを投げ、タスクを読まない")
  void shouldThrowWhenSprintNotFoundOnDetail() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getUrgentTask(SPRINT_ID, TASK_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(taskRepository, taskAssignmentRepository);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、詳細取得はEntityNotFoundExceptionを投げ、タスクを読まない")
  void shouldThrowWhenSprintDeletedOnDetail() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(NOW)));

    assertThatThrownBy(() -> service.getUrgentTask(SPRINT_ID, TASK_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(taskRepository, taskAssignmentRepository);
  }

  // ---- 既存の参照（UC-SP-020・UC-SP-021 の応答作成で使用） ----

  @Test
  @DisplayName("IDでタスクを検索したとき、リポジトリの結果をそのまま返す")
  void shouldFindById() {
    Task task = urgentTask(TASK_ID, SPRINT_ID);
    when(taskRepository.findById(TASK_ID)).thenReturn(Optional.of(task));

    assertThat(service.findById(TASK_ID)).containsSame(task);
  }

  @Test
  @DisplayName("タスクの担当割り当てを検索したとき、リポジトリの結果をそのまま返す")
  void shouldFindAssignments() {
    TaskAssignment a = assignment(9001L, TASK_ID, EMPLOYEE_A);
    when(taskAssignmentRepository.findByTaskId(TASK_ID)).thenReturn(List.of(a));

    assertThat(service.findAssignments(TASK_ID)).containsExactly(a);
  }
}
