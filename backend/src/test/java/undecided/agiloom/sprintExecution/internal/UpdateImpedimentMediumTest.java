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
import undecided.agiloom.sprintExecution.internal.command.UpdateImpedimentCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateImpedimentCommandService;
import undecided.agiloom.sprintExecution.internal.query.ImpedimentQueryService;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.ImpedimentUpdated;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, UpdateImpedimentMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("障害更新の統合テスト（UC-SP-010）")
class UpdateImpedimentMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ImpedimentUpdateEventRecorder impedimentUpdateEventRecorder() {
      return new ImpedimentUpdateEventRecorder();
    }
  }

  static class ImpedimentUpdateEventRecorder {
    @EventListener
    void on(ImpedimentUpdated event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ActivityRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ASSIGNEE_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId NEW_ASSIGNEE_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private UpdateImpedimentCommandService updateImpedimentCommandService;
  @Autowired private ImpedimentQueryService impedimentQueryService;
  @Autowired private ImpedimentRepository impedimentRepository;
  @Autowired private ActivityRepository activityRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 950_000L;

  @BeforeEach
  void setUp() {
    activityRepository.deleteAll();
    impedimentRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint() {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(raw + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.ACTIVE)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return id;
  }

  private SnowflakeId createImpediment(SnowflakeId sprintId, ImpedimentStatus status) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    impedimentRepository.save(
        Impediment.create(
            id,
            sprintId,
            "テスト環境がダウンしている",
            "テストサーバーが起動しない",
            "全テストが実行できない",
            ASSIGNEE_ID,
            status,
            null,
            CREATED_AT,
            CREATED_AT,
            null));
    entityManager.flush();
    entityManager.clear();
    return id;
  }

  private UpdateImpedimentCommand update(
      SnowflakeId sprintId, SnowflakeId impedimentId, ImpedimentStatus status) {
    return UpdateImpedimentCommand.builder()
        .sprintId(sprintId)
        .impedimentId(impedimentId)
        .status(status)
        .assigneeId(NEW_ASSIGNEE_ID)
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  @Test
  @DisplayName("障害を解消済みにしたとき、状態・担当・解消日時がDBに保存されversionが加算される")
  void shouldPersistUpdate() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId id = createImpediment(sprintId, ImpedimentStatus.IN_PROGRESS);

    updateImpedimentCommandService.execute(update(sprintId, id, ImpedimentStatus.RESOLVED));
    entityManager.flush();
    entityManager.clear();

    Impediment found = impedimentQueryService.findById(id).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(ImpedimentStatus.RESOLVED);
    assertThat(found.getAssigneeId()).isEqualTo(NEW_ASSIGNEE_ID);
    assertThat(found.getResolvedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isEqualTo(found.getResolvedAt());
    assertThat(found.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(found.getVersion()).isEqualTo(1L);
  }

  @Test
  @DisplayName("障害を更新したとき、障害更新のアクティビティがDBに記録される")
  void shouldPersistActivity() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId id = createImpediment(sprintId, ImpedimentStatus.NEW);

    updateImpedimentCommandService.execute(update(sprintId, id, ImpedimentStatus.IN_PROGRESS));
    entityManager.flush();
    entityManager.clear();

    List<Activity> activities = activityRepository.findBySprintId(sprintId);
    assertThat(activities).hasSize(1);
    assertThat(activities.get(0).getActivityType()).isEqualTo(ActivityType.IMPEDIMENT_UPDATED);
    assertThat(activities.get(0).getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activities.get(0).getDescription()).isEqualTo("障害を更新: テスト環境がダウンしている");
  }

  @Test
  @DisplayName("障害を更新したとき、ImpedimentUpdatedとActivityRecordedイベントが発行される")
  void shouldPublishEvents() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId id = createImpediment(sprintId, ImpedimentStatus.NEW);

    updateImpedimentCommandService.execute(update(sprintId, id, ImpedimentStatus.IN_PROGRESS));

    assertThat(RECORDED_EVENTS).hasSize(2);
    assertThat(RECORDED_EVENTS.get(0)).isInstanceOf(ImpedimentUpdated.class);
    ImpedimentUpdated updated = (ImpedimentUpdated) RECORDED_EVENTS.get(0);
    assertThat(updated.impedimentId()).isEqualTo(id);
    assertThat(updated.status()).isEqualTo(ImpedimentStatus.IN_PROGRESS);
    assertThat(updated.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(RECORDED_EVENTS.get(1)).isInstanceOf(ActivityRecorded.class);
  }

  @Test
  @DisplayName("許可されない状態遷移のとき、IllegalStateExceptionとなりDBは変わらない")
  void shouldRejectIllegalTransition() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId id = createImpediment(sprintId, ImpedimentStatus.NEW);

    assertThatThrownBy(
            () ->
                updateImpedimentCommandService.execute(
                    update(sprintId, id, ImpedimentStatus.RESOLVED)))
        .isInstanceOf(IllegalStateException.class);
    entityManager.clear();

    Impediment found = impedimentQueryService.findById(id).orElseThrow();
    assertThat(found.getStatus()).isEqualTo(ImpedimentStatus.NEW);
    assertThat(found.getVersion()).isZero();
    assertThat(activityRepository.findBySprintId(sprintId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("障害が存在しないとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenImpedimentMissing() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId missing = SnowflakeId.of(nextId++);

    assertThatThrownBy(
            () ->
                updateImpedimentCommandService.execute(
                    update(sprintId, missing, ImpedimentStatus.IN_PROGRESS)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
