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
import undecided.agiloom.sprintExecution.internal.command.DefineDependencyCommand;
import undecided.agiloom.sprintExecution.internal.command.DefineDependencyCommandService;
import undecided.agiloom.sprintExecution.internal.query.DependencyQueryService;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyDefined;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, DefineDependencyMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("依存関係定義の統合テスト（UC-SP-012）")
class DefineDependencyMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    DependencyEventRecorder dependencyEventRecorder() {
      return new DependencyEventRecorder();
    }
  }

  static class DependencyEventRecorder {
    @EventListener
    void on(DependencyDefined event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ActivityRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 10, 0);

  @Autowired private DefineDependencyCommandService defineDependencyCommandService;
  @Autowired private DependencyQueryService dependencyQueryService;
  @Autowired private DependencyRepository dependencyRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private ActivityRepository activityRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 960_000L;

  @BeforeEach
  void setUp() {
    activityRepository.deleteAll();
    dependencyRepository.deleteAll();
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
            .createdAt(NOW)
            .updatedAt(NOW)
            .build());
    return id;
  }

  private SnowflakeId createItem(SnowflakeId sprintId) {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            sprintId,
            SnowflakeId.of(raw + 500_000L),
            "作業 " + raw,
            TaskStatus.TODO,
            null,
            NOW,
            NOW,
            null));
    return id;
  }

  private DefineDependencyCommand define(
      SnowflakeId sprintId, SnowflakeId source, SnowflakeId target, DependencyType type) {
    return DefineDependencyCommand.builder()
        .sprintId(sprintId)
        .sourceItemId(source)
        .targetItemId(target)
        .dependencyType(type)
        .description("説明")
        .actorEmployeeId(ACTOR_ID)
        .build();
  }

  @Test
  @DisplayName("依存関係を定義したとき、version 0でDBに保存され、アクティビティが記録される")
  void shouldPersistDependency() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId a = createItem(sprintId);
    SnowflakeId b = createItem(sprintId);

    SnowflakeId id =
        defineDependencyCommandService.execute(define(sprintId, a, b, DependencyType.BLOCKS));
    entityManager.flush();
    entityManager.clear();

    Dependency found = dependencyQueryService.findById(id).orElseThrow();
    assertThat(found.getSourceItemId()).isEqualTo(a);
    assertThat(found.getTargetItemId()).isEqualTo(b);
    assertThat(found.getDependencyType()).isEqualTo(DependencyType.BLOCKS);
    assertThat(found.getDescription()).isEqualTo("説明");
    assertThat(found.getVersion()).isZero();
    assertThat(found.getUpdatedAt()).isEqualTo(found.getCreatedAt());
    List<Activity> activities = activityRepository.findBySprintId(sprintId);
    assertThat(activities).hasSize(1);
    assertThat(activities.get(0).getActivityType()).isEqualTo(ActivityType.DEPENDENCY_ADDED);
    assertThat(activities.get(0).getTargetItemId()).isEqualTo(a);
  }

  @Test
  @DisplayName("依存関係を定義したとき、DependencyDefinedとActivityRecordedイベントが発行される")
  void shouldPublishEvents() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId a = createItem(sprintId);
    SnowflakeId b = createItem(sprintId);

    SnowflakeId id =
        defineDependencyCommandService.execute(define(sprintId, a, b, DependencyType.REQUIRES));

    assertThat(RECORDED_EVENTS).hasSize(2);
    assertThat(RECORDED_EVENTS.get(0)).isInstanceOf(DependencyDefined.class);
    DependencyDefined defined = (DependencyDefined) RECORDED_EVENTS.get(0);
    assertThat(defined.dependencyId()).isEqualTo(id);
    assertThat(defined.sprintId()).isEqualTo(sprintId);
    assertThat(defined.dependencyType()).isEqualTo(DependencyType.REQUIRES);
    assertThat(RECORDED_EVENTS.get(1)).isInstanceOf(ActivityRecorded.class);
  }

  @Test
  @DisplayName("既存の依存関係と循環するとき、IllegalStateExceptionとなり保存されない")
  void shouldRejectCycle() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId a = createItem(sprintId);
    SnowflakeId b = createItem(sprintId);
    SnowflakeId c = createItem(sprintId);
    defineDependencyCommandService.execute(define(sprintId, a, b, DependencyType.BLOCKS));
    defineDependencyCommandService.execute(define(sprintId, b, c, DependencyType.BLOCKS));
    entityManager.flush();

    assertThatThrownBy(
            () ->
                defineDependencyCommandService.execute(
                    define(sprintId, c, a, DependencyType.BLOCKS)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(dependencyRepository.findBySourceItemId(c)).isEmpty();
  }

  @Test
  @DisplayName("同じ組の依存関係を重ねて定義するとき、IllegalStateExceptionとなる")
  void shouldRejectDuplicate() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId a = createItem(sprintId);
    SnowflakeId b = createItem(sprintId);
    defineDependencyCommandService.execute(define(sprintId, a, b, DependencyType.RELATES_TO));
    entityManager.flush();

    assertThatThrownBy(
            () ->
                defineDependencyCommandService.execute(
                    define(sprintId, a, b, DependencyType.BLOCKS)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(dependencyRepository.findBySourceItemId(a)).hasSize(1);
  }

  @Test
  @DisplayName("依存先が別スプリントの項目のとき、EntityNotFoundExceptionとなる")
  void shouldRejectItemOfOtherSprint() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId otherSprintId = createSprint();
    SnowflakeId a = createItem(sprintId);
    SnowflakeId other = createItem(otherSprintId);

    assertThatThrownBy(
            () ->
                defineDependencyCommandService.execute(
                    define(sprintId, a, other, DependencyType.BLOCKS)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
