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
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.internal.query.TaskQueryService;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.agiloom.sprintExecution.spi.TaskType;
import undecided.agiloom.sprintExecution.spi.UrgentTaskRegistered;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RegisterUrgentTaskMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Urgentタスク登録の統合テスト（UC-SP-020）")
class RegisterUrgentTaskMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    UrgentTaskEventRecorder urgentTaskEventRecorder() {
      return new UrgentTaskEventRecorder();
    }
  }

  static class UrgentTaskEventRecorder {
    @EventListener
    void on(UrgentTaskRegistered event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);

  @Autowired private RegisterUrgentTaskCommandService registerUrgentTaskCommandService;
  @Autowired private TaskQueryService taskQueryService;
  @Autowired private TaskRepository taskRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 960_000L;

  @BeforeEach
  void setUp() {
    taskRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint(@Nullable LocalDateTime deletedAt) {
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
            .deletedAt(deletedAt)
            .build());
    return id;
  }

  private RegisterUrgentTaskCommand register(SnowflakeId sprintId) {
    return RegisterUrgentTaskCommand.builder()
        .sprintId(sprintId)
        .title("本番障害の対応")
        .description("決済APIが500を返す")
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  @Test
  @DisplayName("Urgentタスクを登録したとき、種類URGENT・状態TODO・version 0でSprintに直接所属して保存される")
  void shouldPersistUrgentTask() {
    SnowflakeId sprintId = createSprint(null);

    SnowflakeId id = registerUrgentTaskCommandService.execute(register(sprintId));
    entityManager.flush();
    entityManager.clear();

    Task found = taskQueryService.findById(id).orElseThrow();
    assertThat(found.getSprintId()).isEqualTo(sprintId);
    assertThat(found.getTitle()).isEqualTo("本番障害の対応");
    assertThat(found.getDescription()).isEqualTo("決済APIが500を返す");
    assertThat(found.getTaskType()).isEqualTo(TaskType.URGENT);
    assertThat(found.getStatus()).isEqualTo(TaskStatus.TODO);
    assertThat(found.getVersion()).isZero();
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isEqualTo(found.getCreatedAt());
    assertThat(found.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("DBの種類と状態の列には、表示ラベルや序数ではなくコード値（URGENT・TODO）が保存される")
  void shouldStoreCodeValues() {
    SnowflakeId sprintId = createSprint(null);

    registerUrgentTaskCommandService.execute(register(sprintId));
    entityManager.flush();
    entityManager.clear();

    // @Id には AttributeConverter が適用されず、ddl-auto で作られる id 列の型が BIGINT にならないため、
    // テストごとに新しく作る sprint_id（変換後は BIGINT）で行を特定する
    List<?> rows =
        entityManager
            .createNativeQuery(
                "select task_type, status from undecided_ag.tasks where sprint_id = ?1")
            .setParameter(1, sprintId.value())
            .getResultList();
    assertThat(rows).hasSize(1);
    Object[] row = (Object[]) rows.get(0);
    assertThat(row[0]).hasToString("URGENT");
    assertThat(row[1]).hasToString("TODO");
  }

  @Test
  @DisplayName("Urgentタスクを登録しても、Sprint Backlog項目（User Story）は作られない")
  void shouldNotCreateSprintBacklogItem() {
    SnowflakeId sprintId = createSprint(null);

    registerUrgentTaskCommandService.execute(register(sprintId));
    entityManager.flush();
    entityManager.clear();

    assertThat(sprintBacklogItemRepository.findBySprintId(sprintId)).isEmpty();
  }

  @Test
  @DisplayName("説明を省略し、タイトルと説明が最大文字数ちょうどのときも、DBに保存できる")
  void shouldPersistBoundaryValues() {
    SnowflakeId sprintId = createSprint(null);
    RegisterUrgentTaskCommand withoutDescription = register(sprintId);
    withoutDescription.setDescription(null);
    RegisterUrgentTaskCommand maxLength = register(sprintId);
    maxLength.setTitle("a".repeat(Task.TITLE_MAX_LENGTH));
    maxLength.setDescription("b".repeat(Task.DESCRIPTION_MAX_LENGTH));

    SnowflakeId withoutDescriptionId = registerUrgentTaskCommandService.execute(withoutDescription);
    SnowflakeId maxLengthId = registerUrgentTaskCommandService.execute(maxLength);
    entityManager.flush();
    entityManager.clear();

    assertThat(taskQueryService.findById(withoutDescriptionId).orElseThrow().getDescription())
        .isNull();
    Task found = taskQueryService.findById(maxLengthId).orElseThrow();
    assertThat(found.getTitle()).hasSize(Task.TITLE_MAX_LENGTH);
    assertThat(found.getDescription()).hasSize(Task.DESCRIPTION_MAX_LENGTH);
  }

  @Test
  @DisplayName("Urgentタスクを登録したとき、UrgentTaskRegisteredイベントが1件発行される")
  void shouldPublishEvent() {
    SnowflakeId sprintId = createSprint(null);

    SnowflakeId id = registerUrgentTaskCommandService.execute(register(sprintId));

    assertThat(RECORDED_EVENTS).hasSize(1);
    UrgentTaskRegistered registered = (UrgentTaskRegistered) RECORDED_EVENTS.get(0);
    assertThat(registered.taskId()).isEqualTo(id);
    assertThat(registered.sprintId()).isEqualTo(sprintId);
    assertThat(registered.title()).isEqualTo("本番障害の対応");
    assertThat(registered.registeredBy()).isEqualTo(ACTOR_ID);
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり何も保存・発行されない")
  void shouldThrowNotFoundWhenSprintMissing() {
    SnowflakeId missing = SnowflakeId.of(nextId++);

    assertThatThrownBy(() -> registerUrgentTaskCommandService.execute(register(missing)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(taskRepository.count()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなり何も保存・発行されない")
  void shouldThrowNotFoundWhenSprintDeleted() {
    SnowflakeId deleted = createSprint(LocalDateTime.of(2026, 12, 10, 9, 0));

    assertThatThrownBy(() -> registerUrgentTaskCommandService.execute(register(deleted)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(taskRepository.count()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
