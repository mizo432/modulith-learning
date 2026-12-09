package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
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
import undecided.agiloom.sprintExecution.internal.command.RegisterImpedimentCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterImpedimentCommandService;
import undecided.agiloom.sprintExecution.internal.query.ImpedimentQueryService;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentRegistered;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RegisterImpedimentMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("障害登録の統合テスト（UC-SP-009）")
class RegisterImpedimentMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ImpedimentEventRecorder impedimentEventRecorder() {
      return new ImpedimentEventRecorder();
    }
  }

  static class ImpedimentEventRecorder {
    @EventListener
    void on(ImpedimentRegistered event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ActivityRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ASSIGNEE_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);

  @Autowired private RegisterImpedimentCommandService registerImpedimentCommandService;
  @Autowired private ImpedimentQueryService impedimentQueryService;
  @Autowired private ImpedimentRepository impedimentRepository;
  @Autowired private ActivityRepository activityRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 940_000L;

  @BeforeEach
  void setUp() {
    activityRepository.deleteAll();
    impedimentRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint() {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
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

  private RegisterImpedimentCommand register(SnowflakeId sprintId) {
    return RegisterImpedimentCommand.builder()
        .sprintId(sprintId)
        .title("テスト環境がダウンしている")
        .description("テストサーバーが起動せず、テストが実行できない")
        .impact("全テストが実行できない")
        .assigneeId(ASSIGNEE_ID)
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  @Test
  @DisplayName("障害を登録したとき、状態NEW・version 0でDBに保存される")
  void shouldPersistImpediment() {
    SnowflakeId sprintId = createSprint();

    SnowflakeId id = registerImpedimentCommandService.execute(register(sprintId));
    entityManager.flush();
    entityManager.clear();

    Impediment found = impedimentQueryService.findById(id).orElseThrow();
    assertThat(found.getSprintId()).isEqualTo(sprintId);
    assertThat(found.getTitle()).isEqualTo("テスト環境がダウンしている");
    assertThat(found.getDescription()).isEqualTo("テストサーバーが起動せず、テストが実行できない");
    assertThat(found.getImpact()).isEqualTo("全テストが実行できない");
    assertThat(found.getAssigneeId()).isEqualTo(ASSIGNEE_ID);
    assertThat(found.getStatus()).isEqualTo(ImpedimentStatus.NEW);
    assertThat(found.getResolvedAt()).isNull();
    assertThat(found.getVersion()).isZero();
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isEqualTo(found.getCreatedAt());
    assertThat(impedimentRepository.findBySprintId(sprintId)).hasSize(1);
  }

  @Test
  @DisplayName("阻害要因が最大文字数ちょうどのとき、DBに保存できる")
  void shouldPersistMaxLengthDescription() {
    SnowflakeId sprintId = createSprint();
    RegisterImpedimentCommand command = register(sprintId);
    command.setTitle("a".repeat(Impediment.TITLE_MAX_LENGTH));
    command.setDescription("b".repeat(Impediment.DESCRIPTION_MAX_LENGTH));
    command.setImpact("c".repeat(Impediment.IMPACT_MAX_LENGTH));

    SnowflakeId id = registerImpedimentCommandService.execute(command);
    entityManager.flush();
    entityManager.clear();

    Impediment found = impedimentQueryService.findById(id).orElseThrow();
    assertThat(found.getDescription()).hasSize(Impediment.DESCRIPTION_MAX_LENGTH);
  }

  @Test
  @DisplayName("障害を登録したとき、障害登録のアクティビティがDBに記録される")
  void shouldPersistActivity() {
    SnowflakeId sprintId = createSprint();

    registerImpedimentCommandService.execute(register(sprintId));
    entityManager.flush();
    entityManager.clear();

    List<Activity> activities = activityRepository.findBySprintId(sprintId);
    assertThat(activities).hasSize(1);
    Activity activity = activities.get(0);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.IMPEDIMENT_ADDED);
    assertThat(activity.getDescription()).isEqualTo("障害を登録: テスト環境がダウンしている");
    // NULL 列は SnowflakeId 変換で値 null の SnowflakeId として読み戻される
    assertThat(activity.getTargetItemId())
        .satisfiesAnyOf(
            targetItemId -> assertThat(targetItemId).isNull(),
            targetItemId -> assertThat(targetItemId.value()).isNull());
  }

  @Test
  @DisplayName("障害を登録したとき、ImpedimentRegisteredとActivityRecordedイベントが発行される")
  void shouldPublishEvents() {
    SnowflakeId sprintId = createSprint();

    SnowflakeId id = registerImpedimentCommandService.execute(register(sprintId));

    assertThat(RECORDED_EVENTS).hasSize(2);
    assertThat(RECORDED_EVENTS.get(0)).isInstanceOf(ImpedimentRegistered.class);
    ImpedimentRegistered registered = (ImpedimentRegistered) RECORDED_EVENTS.get(0);
    assertThat(registered.impedimentId()).isEqualTo(id);
    assertThat(registered.sprintId()).isEqualTo(sprintId);
    assertThat(registered.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(RECORDED_EVENTS.get(1)).isInstanceOf(ActivityRecorded.class);
    assertThat(((ActivityRecorded) RECORDED_EVENTS.get(1)).activityType())
        .isEqualTo(ActivityType.IMPEDIMENT_ADDED);
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり何も保存されない")
  void shouldThrowNotFoundWhenSprintMissing() {
    SnowflakeId missing = SnowflakeId.of(nextId++);

    assertThatThrownBy(() -> registerImpedimentCommandService.execute(register(missing)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(impedimentRepository.findBySprintId(missing)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
