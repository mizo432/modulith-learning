package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.command.UpdateUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.agiloom.sprintExecution.spi.TaskType;
import undecided.agiloom.sprintExecution.spi.UrgentTaskUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, UpdateUrgentTaskMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Urgentタスク更新の統合テスト（UC-SP-021）")
class UpdateUrgentTaskMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    UrgentTaskUpdateEventRecorder urgentTaskUpdateEventRecorder() {
      return new UrgentTaskUpdateEventRecorder();
    }
  }

  static class UrgentTaskUpdateEventRecorder {
    @EventListener
    void on(UrgentTaskUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId EMPLOYEE_A = SnowflakeId.of(8101L);
  private static final SnowflakeId EMPLOYEE_B = SnowflakeId.of(8102L);
  private static final SnowflakeId EMPLOYEE_C = SnowflakeId.of(8103L);

  @Autowired private RegisterUrgentTaskCommandService registerUrgentTaskCommandService;
  @Autowired private UpdateUrgentTaskCommandService updateUrgentTaskCommandService;
  @Autowired private TaskQueryService taskQueryService;
  @Autowired private TaskRepository taskRepository;
  @Autowired private TaskAssignmentRepository taskAssignmentRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 970_000L;

  @BeforeEach
  void setUp() {
    taskAssignmentRepository.deleteAll();
    taskRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint() {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    LocalDateTime now = LocalDateTime.of(2026, 12, 11, 10, 0);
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

  /** 本番の登録経路（UC-SP-020）で Urgent タスクを登録し、DB へ書き出して永続化コンテキストを空にする。 */
  private SnowflakeId registerUrgentTask(SnowflakeId sprintId) {
    SnowflakeId id =
        registerUrgentTaskCommandService.execute(
            RegisterUrgentTaskCommand.builder()
                .sprintId(sprintId)
                .title("本番障害の対応")
                .description("決済APIが500を返す")
                .actorEmployeeId(ACTOR_ID)
                .build());
    flushAndClear();
    return id;
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private SnowflakeId update(
      SnowflakeId sprintId,
      SnowflakeId taskId,
      TaskStatus status,
      @Nullable List<SnowflakeId> assigneeIds,
      @Nullable Integer priority) {
    SnowflakeId id =
        updateUrgentTaskCommandService.execute(
            UpdateUrgentTaskCommand.builder()
                .sprintId(sprintId)
                .taskId(taskId)
                .status(status)
                .assigneeIds(assigneeIds)
                .priority(priority)
                .actorEmployeeId(ACTOR_ID)
                .build());
    flushAndClear();
    return id;
  }

  private UpdateUrgentTaskCommand command(SnowflakeId sprintId, SnowflakeId taskId) {
    return UpdateUrgentTaskCommand.builder()
        .sprintId(sprintId)
        .taskId(taskId)
        .status(TaskStatus.IN_PROGRESS)
        .assigneeIds(List.of(EMPLOYEE_A))
        .priority(1)
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  @Test
  @DisplayName("未着手のUrgentタスクを作業中・優先順位1・担当者2人に更新したとき、DBに保存されversionが加算される")
  void shouldPersistUpdate() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);

    SnowflakeId returned =
        update(sprintId, taskId, TaskStatus.IN_PROGRESS, List.of(EMPLOYEE_A, EMPLOYEE_B), 1);

    assertThat(returned).isEqualTo(taskId);
    Task found = taskQueryService.findById(taskId).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(found.getPriority()).isEqualTo(1);
    assertThat(found.getCompletedAt()).isNull();
    assertThat(found.getVersion()).isEqualTo(1L);
    assertThat(found.getUpdatedAt()).isAfterOrEqualTo(found.getCreatedAt());
    assertThat(taskQueryService.findAssignments(taskId))
        .extracting(TaskAssignment::getEmployeeId)
        .containsExactlyInAnyOrder(EMPLOYEE_A, EMPLOYEE_B);
  }

  @Test
  @DisplayName("担当者[A,B]を[B,C]に更新したとき、Aの割り当てが削除されCが追加され、Bの割り当ては同じ行のまま残る")
  void shouldReplaceAssigneesKeepingUnchangedRows() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);
    update(sprintId, taskId, TaskStatus.IN_PROGRESS, List.of(EMPLOYEE_A, EMPLOYEE_B), null);
    TaskAssignment before =
        taskQueryService.findAssignments(taskId).stream()
            .filter(assignment -> assignment.getEmployeeId().equals(EMPLOYEE_B))
            .findFirst()
            .orElseThrow();

    update(sprintId, taskId, TaskStatus.IN_PROGRESS, List.of(EMPLOYEE_B, EMPLOYEE_C), null);

    List<TaskAssignment> after = taskQueryService.findAssignments(taskId);
    assertThat(after)
        .extracting(TaskAssignment::getEmployeeId)
        .containsExactlyInAnyOrder(EMPLOYEE_B, EMPLOYEE_C);
    TaskAssignment kept =
        after.stream()
            .filter(assignment -> assignment.getEmployeeId().equals(EMPLOYEE_B))
            .findFirst()
            .orElseThrow();
    assertThat(kept.getId()).isEqualTo(before.getId());
    assertThat(kept.getAssignedAt()).isEqualTo(before.getAssignedAt());
  }

  @Test
  @DisplayName("担当者を重複して指定したとき、割り当ては1件にまとまる")
  void shouldDeduplicateAssignees() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);

    update(sprintId, taskId, TaskStatus.TODO, List.of(EMPLOYEE_A, EMPLOYEE_A), null);

    assertThat(taskQueryService.findAssignments(taskId))
        .extracting(TaskAssignment::getEmployeeId)
        .containsExactly(EMPLOYEE_A);
  }

  @Test
  @DisplayName("担当者と優先順位を省略して更新したとき、割り当ては0件になり優先順位はクリアされる")
  void shouldClearAssigneesAndPriority() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);
    update(sprintId, taskId, TaskStatus.IN_PROGRESS, List.of(EMPLOYEE_A, EMPLOYEE_B), 2);

    update(sprintId, taskId, TaskStatus.IN_PROGRESS, null, null);

    assertThat(taskQueryService.findAssignments(taskId)).isEmpty();
    assertThat(taskQueryService.findById(taskId).orElseThrow().getPriority()).isNull();
  }

  @Test
  @DisplayName("作業中から完了に更新したとき、完了日時が更新日時と同じ時刻でDBに保存される")
  void shouldPersistCompletedAt() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);
    update(sprintId, taskId, TaskStatus.IN_PROGRESS, null, null);

    update(sprintId, taskId, TaskStatus.DONE, null, null);

    Task found = taskQueryService.findById(taskId).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(TaskStatus.DONE);
    assertThat(found.getCompletedAt()).isNotNull().isEqualTo(found.getUpdatedAt());
  }

  @Test
  @DisplayName("DBの状態列には表示ラベルや序数ではなくコード値（IN_REVIEW）が、優先順位列には数値が保存される")
  void shouldStoreCodeValueAndPriority() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);
    update(sprintId, taskId, TaskStatus.IN_PROGRESS, null, null);

    update(sprintId, taskId, TaskStatus.IN_REVIEW, null, 3);

    // @Id には AttributeConverter が適用されず、ddl-auto で作られる id 列の型が BIGINT にならないため、
    // テストごとに新しく作る sprint_id（変換後は BIGINT）で行を特定する
    List<?> rows =
        entityManager
            .createNativeQuery(
                "select status, priority from undecided_ag.tasks where sprint_id = ?1")
            .setParameter(1, sprintId.value())
            .getResultList();
    assertThat(rows).hasSize(1);
    Object[] row = (Object[]) rows.get(0);
    assertThat(row[0]).hasToString("IN_REVIEW");
    assertThat(row[1]).hasToString("3");
  }

  @Test
  @DisplayName("更新したとき、UrgentTaskUpdatedイベントが1件発行され、更新前後の状態と担当者を含む")
  void shouldPublishEvent() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);

    update(sprintId, taskId, TaskStatus.IN_PROGRESS, List.of(EMPLOYEE_A), 2);

    assertThat(RECORDED_EVENTS).hasSize(1);
    UrgentTaskUpdated updated = (UrgentTaskUpdated) RECORDED_EVENTS.get(0);
    assertThat(updated.taskId()).isEqualTo(taskId);
    assertThat(updated.sprintId()).isEqualTo(sprintId);
    assertThat(updated.oldStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(updated.newStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
    assertThat(updated.assigneeIds()).containsExactly(EMPLOYEE_A);
    assertThat(updated.priority()).isEqualTo(2);
    assertThat(updated.completedAt()).isNull();
    assertThat(updated.updatedBy()).isEqualTo(ACTOR_ID);
  }

  @Test
  @DisplayName("未着手から完了へ更新しようとしたとき、IllegalStateExceptionとなり状態・担当者は変わらずイベントも発行されない")
  void shouldRejectInvalidTransition() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);

    UpdateUrgentTaskCommand toDone = command(sprintId, taskId);
    toDone.setStatus(TaskStatus.DONE);
    assertThatThrownBy(() -> updateUrgentTaskCommandService.execute(toDone))
        .isInstanceOf(IllegalStateException.class);
    entityManager.clear();

    Task found = taskQueryService.findById(taskId).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(found.getPriority()).isNull();
    assertThat(found.getCompletedAt()).isNull();
    assertThat(taskQueryService.findAssignments(taskId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("タスクが別のスプリントに所属するとき、EntityNotFoundExceptionとなり更新されない")
  void shouldThrowNotFoundWhenTaskInOtherSprint() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId otherSprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);

    assertThatThrownBy(() -> updateUrgentTaskCommandService.execute(command(otherSprintId, taskId)))
        .isInstanceOf(EntityNotFoundException.class);
    entityManager.clear();

    assertThat(taskQueryService.findById(taskId).orElseThrow().getStatus())
        .isEqualTo(TaskStatus.TODO);
    assertThat(taskQueryService.findAssignments(taskId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("タスクが存在しないとき、EntityNotFoundExceptionとなり何も保存・発行されない")
  void shouldThrowNotFoundWhenTaskMissing() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId missing = SnowflakeId.of(nextId++);

    assertThatThrownBy(() -> updateUrgentTaskCommandService.execute(command(sprintId, missing)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(taskAssignmentRepository.count()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり何も保存・発行されない")
  void shouldThrowNotFoundWhenSprintMissing() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerUrgentTask(sprintId);
    SnowflakeId missingSprint = SnowflakeId.of(nextId++);

    assertThatThrownBy(
            () -> updateUrgentTaskCommandService.execute(command(missingSprint, taskId)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(taskAssignmentRepository.count()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("論理削除済みのタスク、またはURGENT以外のタスクは、EntityNotFoundExceptionとなり更新されない")
  void shouldThrowNotFoundWhenTaskDeletedOrNotUrgent() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId deletedTaskId = registerUrgentTask(sprintId);
    SnowflakeId storyTaskId = registerUrgentTask(sprintId);
    Task deleted = taskRepository.findById(deletedTaskId).orElseThrow();
    ReflectionTestUtils.setField(deleted, "deletedAt", LocalDateTime.of(2026, 12, 10, 9, 0));
    Task story = taskRepository.findById(storyTaskId).orElseThrow();
    ReflectionTestUtils.setField(story, "taskType", TaskType.STORY);
    flushAndClear();

    assertThatThrownBy(
            () -> updateUrgentTaskCommandService.execute(command(sprintId, deletedTaskId)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThatThrownBy(() -> updateUrgentTaskCommandService.execute(command(sprintId, storyTaskId)))
        .isInstanceOf(EntityNotFoundException.class);
    entityManager.clear();

    assertThat(taskQueryService.findById(deletedTaskId).orElseThrow().getStatus())
        .isEqualTo(TaskStatus.TODO);
    assertThat(taskQueryService.findById(storyTaskId).orElseThrow().getStatus())
        .isEqualTo(TaskStatus.TODO);
    assertThat(taskAssignmentRepository.count()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
