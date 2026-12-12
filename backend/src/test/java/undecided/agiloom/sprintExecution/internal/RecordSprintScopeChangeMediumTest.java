package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.StreamSupport;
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
import undecided.agiloom.sprintExecution.internal.command.RecordSprintScopeChangeCommand;
import undecided.agiloom.sprintExecution.internal.command.RecordSprintScopeChangeCommandService;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintScopeChangeQueryService;
import undecided.agiloom.sprintExecution.spi.ScopeChangeType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;
import undecided.agiloom.sprintExecution.spi.SprintScopeChangeRecorded;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  RecordSprintScopeChangeMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("Sprint Scope Change記録の統合テスト（UC-SP-024）")
class RecordSprintScopeChangeMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    SprintScopeChangeEventRecorder sprintScopeChangeEventRecorder() {
      return new SprintScopeChangeEventRecorder();
    }
  }

  static class SprintScopeChangeEventRecorder {
    @EventListener
    void on(SprintScopeChangeRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);

  @Autowired private RecordSprintScopeChangeCommandService recordSprintScopeChangeCommandService;
  @Autowired private RegisterUrgentTaskCommandService registerUrgentTaskCommandService;
  @Autowired private SprintScopeChangeQueryService sprintScopeChangeQueryService;
  @Autowired private SprintScopeChangeRepository sprintScopeChangeRepository;
  @Autowired private TaskRepository taskRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 970_000L;

  @BeforeEach
  void setUp() {
    sprintScopeChangeRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint(@Nullable LocalDateTime deletedAt) {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    LocalDateTime now = LocalDateTime.of(2026, 12, 12, 10, 0);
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
            .deletedAt(deletedAt)
            .build());
    return id;
  }

  private SnowflakeId registerUrgentTask(SnowflakeId sprintId) {
    return registerUrgentTaskCommandService.execute(
        RegisterUrgentTaskCommand.builder()
            .sprintId(sprintId)
            .title("本番障害の対応")
            .actorEmployeeId(ACTOR_ID)
            .build());
  }

  private RecordSprintScopeChangeCommand command(
      SnowflakeId sprintId, SnowflakeId taskId, ScopeChangeType type, @Nullable String reason) {
    return RecordSprintScopeChangeCommand.builder()
        .sprintId(sprintId)
        .taskId(taskId)
        .changeType(type)
        .reason(reason)
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  private SnowflakeId record(SnowflakeId sprintId, SnowflakeId taskId, ScopeChangeType type) {
    return recordSprintScopeChangeCommandService.execute(command(sprintId, taskId, type, null));
  }

  private List<SprintScopeChange> changesOf(SnowflakeId taskId) {
    return StreamSupport.stream(sprintScopeChangeRepository.findAll().spliterator(), false)
        .filter(change -> change.getTaskId().equals(taskId))
        .toList();
  }

  @Test
  @DisplayName("追加を記録したとき、変更種別・対象・記録者・理由・記録日時・version 0で保存され、再読込で同じ内容を取得できる")
  void shouldPersistAdd() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = registerUrgentTask(sprintId);

    SnowflakeId id =
        recordSprintScopeChangeCommandService.execute(
            command(sprintId, taskId, ScopeChangeType.ADD, "本番障害のため"));
    entityManager.flush();
    entityManager.clear();

    SprintScopeChange found = sprintScopeChangeQueryService.findById(id).orElseThrow();
    assertThat(found.getSprintId()).isEqualTo(sprintId);
    assertThat(found.getTaskId()).isEqualTo(taskId);
    assertThat(found.getChangeType()).isEqualTo(ScopeChangeType.ADD);
    assertThat(found.getReason()).isEqualTo("本番障害のため");
    assertThat(found.getChangedBy()).isEqualTo(ACTOR_ID);
    assertThat(found.getChangedAt()).isNotNull();
    assertThat(found.getVersion()).isZero();
  }

  @Test
  @DisplayName("DBの変更種別の列には、表示ラベルや序数ではなくコード値（ADD）が保存される")
  void shouldStoreCodeValue() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = registerUrgentTask(sprintId);

    record(sprintId, taskId, ScopeChangeType.ADD);
    entityManager.flush();
    entityManager.clear();

    // @Id には AttributeConverter が適用されず、ddl-auto で作られる id 列の型が BIGINT にならないため、
    // テストごとに新しく作る sprint_id（変換後は BIGINT）で行を特定する
    List<?> rows =
        entityManager
            .createNativeQuery(
                "select change_type from undecided_ag.sprint_scope_changes where sprint_id = ?1")
            .setParameter(1, sprintId.value())
            .getResultList();
    assertThat(rows).hasSize(1);
    assertThat(rows.get(0)).hasToString("ADD");
  }

  @Test
  @DisplayName("理由を省略したとき、および理由が最大文字数ちょうどのとき、DBに保存できる")
  void shouldPersistReasonBoundaries() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId withoutReasonTask = registerUrgentTask(sprintId);
    SnowflakeId maxLengthTask = registerUrgentTask(sprintId);

    SnowflakeId withoutReasonId = record(sprintId, withoutReasonTask, ScopeChangeType.ADD);
    SnowflakeId maxLengthId =
        recordSprintScopeChangeCommandService.execute(
            command(
                sprintId,
                maxLengthTask,
                ScopeChangeType.ADD,
                "a".repeat(SprintScopeChange.REASON_MAX_LENGTH)));
    entityManager.flush();
    entityManager.clear();

    assertThat(sprintScopeChangeQueryService.findById(withoutReasonId).orElseThrow().getReason())
        .isNull();
    assertThat(sprintScopeChangeQueryService.findById(maxLengthId).orElseThrow().getReason())
        .hasSize(SprintScopeChange.REASON_MAX_LENGTH);
  }

  @Test
  @DisplayName("追加→削除→再追加を記録したとき、3件がその順に保存され、タスクは論理削除されず状態も変わらない")
  void shouldPersistAddRemoveAdd() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = registerUrgentTask(sprintId);

    record(sprintId, taskId, ScopeChangeType.ADD);
    record(sprintId, taskId, ScopeChangeType.REMOVE);
    record(sprintId, taskId, ScopeChangeType.ADD);
    entityManager.flush();
    entityManager.clear();

    assertThat(changesOf(taskId))
        .extracting(SprintScopeChange::getChangeType)
        .containsExactlyInAnyOrder(
            ScopeChangeType.ADD, ScopeChangeType.REMOVE, ScopeChangeType.ADD);
    Task task = taskRepository.findById(taskId).orElseThrow();
    assertThat(task.getDeletedAt()).isNull();
    assertThat(task.getStatus()).isEqualTo(TaskStatus.TODO);
  }

  @Test
  @DisplayName("記録したとき、SprintScopeChangeRecordedイベントが1件発行される")
  void shouldPublishEvent() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = registerUrgentTask(sprintId);

    SnowflakeId id = record(sprintId, taskId, ScopeChangeType.ADD);

    assertThat(RECORDED_EVENTS).hasSize(1);
    SprintScopeChangeRecorded recorded = (SprintScopeChangeRecorded) RECORDED_EVENTS.get(0);
    assertThat(recorded.scopeChangeId()).isEqualTo(id);
    assertThat(recorded.sprintId()).isEqualTo(sprintId);
    assertThat(recorded.taskId()).isEqualTo(taskId);
    assertThat(recorded.changeType()).isEqualTo(ScopeChangeType.ADD);
    assertThat(recorded.changedBy()).isEqualTo(ACTOR_ID);
  }

  @Test
  @DisplayName("追加済みのタスクに追加を記録したとき、IllegalStateExceptionとなり記録もイベントも増えない")
  void shouldRejectDuplicateAdd() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = registerUrgentTask(sprintId);
    record(sprintId, taskId, ScopeChangeType.ADD);
    RECORDED_EVENTS.clear();

    assertThatThrownBy(() -> record(sprintId, taskId, ScopeChangeType.ADD))
        .isInstanceOf(IllegalStateException.class);
    assertThat(changesOf(taskId)).hasSize(1);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("記録のないタスク、および削除済みとして記録したタスクに削除を記録したとき、IllegalStateExceptionとなり記録が増えない")
  void shouldRejectRemoveWhenNotInScope() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId neverAdded = registerUrgentTask(sprintId);
    SnowflakeId removed = registerUrgentTask(sprintId);
    record(sprintId, removed, ScopeChangeType.ADD);
    record(sprintId, removed, ScopeChangeType.REMOVE);

    assertThatThrownBy(() -> record(sprintId, neverAdded, ScopeChangeType.REMOVE))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> record(sprintId, removed, ScopeChangeType.REMOVE))
        .isInstanceOf(IllegalStateException.class);
    assertThat(changesOf(neverAdded)).isEmpty();
    assertThat(changesOf(removed)).hasSize(2);
  }

  @Test
  @DisplayName("タスクが別スプリントに所属するとき、EntityNotFoundExceptionとなり何も保存・発行されない")
  void shouldThrowNotFoundWhenTaskInOtherSprint() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId otherSprintId = createSprint(null);
    SnowflakeId taskId = registerUrgentTask(otherSprintId);

    assertThatThrownBy(() -> record(sprintId, taskId, ScopeChangeType.ADD))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(sprintScopeChangeRepository.count()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなり何も保存・発行されない")
  void shouldThrowNotFoundWhenSprintDeleted() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId taskId = registerUrgentTask(sprintId);
    Sprint sprint = sprintRepository.findById(sprintId).orElseThrow();
    ReflectionTestUtils.setField(sprint, "deletedAt", LocalDateTime.of(2026, 12, 12, 11, 0));
    entityManager.flush();
    RECORDED_EVENTS.clear();

    assertThatThrownBy(() -> record(sprintId, taskId, ScopeChangeType.ADD))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(sprintScopeChangeRepository.count()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
