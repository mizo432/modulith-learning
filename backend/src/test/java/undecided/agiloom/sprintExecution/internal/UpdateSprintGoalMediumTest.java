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
import undecided.agiloom.sprintExecution.internal.command.SetSprintGoalCommand;
import undecided.agiloom.sprintExecution.internal.command.SetSprintGoalCommandService;
import undecided.agiloom.sprintExecution.internal.command.UpdateSprintGoalCommand;
import undecided.agiloom.sprintExecution.internal.command.UpdateSprintGoalCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintGoalQueryService;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.agiloom.sprintExecution.spi.SprintGoalUpdated;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  UpdateSprintGoalMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("Sprint Goal更新の統合テスト（UC-SP-005）")
class UpdateSprintGoalMediumTest {

  static final List<SprintGoalUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    SprintGoalUpdatedRecorder sprintGoalUpdatedRecorder() {
      return new SprintGoalUpdatedRecorder();
    }
  }

  static class SprintGoalUpdatedRecorder {
    @EventListener
    void on(SprintGoalUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private SetSprintGoalCommandService setSprintGoalCommandService;
  @Autowired private UpdateSprintGoalCommandService updateSprintGoalCommandService;
  @Autowired private SprintGoalQueryService sprintGoalQueryService;
  @Autowired private SprintGoalRepository sprintGoalRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextSprintId = 920_000L;

  @BeforeEach
  void setUp() {
    sprintGoalRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId createSprint() {
    long raw = nextSprintId++;
    SnowflakeId id = SnowflakeId.of(raw);
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(raw + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.PLANNED)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(now)
            .updatedAt(now)
            .build());
    return id;
  }

  private SnowflakeId setGoal(SnowflakeId sprintId) {
    SnowflakeId id =
        setSprintGoalCommandService.execute(
            SetSprintGoalCommand.builder()
                .sprintId(sprintId)
                .goalDescription("ログイン機能を完成させる")
                .relatedItems("PBI-1, PBI-2")
                .build());
    entityManager.flush();
    entityManager.clear();
    return id;
  }

  private UpdateSprintGoalCommand update(SnowflakeId sprintId, String relatedItems) {
    return UpdateSprintGoalCommand.builder()
        .sprintId(sprintId)
        .goalDescription("決済機能を完成させる")
        .relatedItems(relatedItems)
        .build();
  }

  @Test
  @DisplayName("Sprint Goalを更新したとき、DBに反映され、作成日時は変わらずversionが加算される")
  void shouldPersistUpdatedSprintGoal() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId goalId = setGoal(sprintId);
    SprintGoal before = sprintGoalQueryService.findById(goalId).orElseThrow();
    LocalDateTime createdAt = before.getCreatedAt();
    Long versionBefore = before.getVersion();
    entityManager.clear();

    SnowflakeId id = updateSprintGoalCommandService.execute(update(sprintId, "PBI-3"));
    entityManager.flush();
    entityManager.clear();

    assertThat(id).isEqualTo(goalId);
    SprintGoal found = sprintGoalQueryService.findById(goalId).orElseThrow();
    assertThat(found.getSprintId()).isEqualTo(sprintId);
    assertThat(found.getGoalDescription()).isEqualTo("決済機能を完成させる");
    assertThat(found.getRelatedItems()).isEqualTo("PBI-3");
    assertThat(found.getCreatedAt()).isEqualTo(createdAt);
    assertThat(found.getUpdatedAt()).isNotNull();
    assertThat(found.getVersion()).isEqualTo(versionBefore + 1);
  }

  @Test
  @DisplayName("関連項目を指定せずに更新したとき、関連項目が消去される")
  void shouldClearRelatedItems() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId goalId = setGoal(sprintId);

    updateSprintGoalCommandService.execute(update(sprintId, null));
    entityManager.flush();
    entityManager.clear();

    assertThat(sprintGoalQueryService.findById(goalId).orElseThrow().getRelatedItems()).isNull();
  }

  @Test
  @DisplayName("Sprint Goalを更新したとき、SprintGoalUpdatedイベントが発行される")
  void shouldPublishSprintGoalUpdated() {
    SnowflakeId sprintId = createSprint();
    SnowflakeId goalId = setGoal(sprintId);

    updateSprintGoalCommandService.execute(update(sprintId, "PBI-3"));

    assertThat(RECORDED_EVENTS).hasSize(1);
    SprintGoalUpdated event = RECORDED_EVENTS.get(0);
    assertThat(event.sprintGoalId()).isEqualTo(goalId);
    assertThat(event.sprintId()).isEqualTo(sprintId);
    assertThat(event.goalDescription()).isEqualTo("決済機能を完成させる");
    assertThat(event.relatedItems()).isEqualTo("PBI-3");
    assertThat(event.occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("Sprint Goalが未設定のスプリントを更新したとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenGoalNotSet() {
    SnowflakeId sprintId = createSprint();

    assertThatThrownBy(() -> updateSprintGoalCommandService.execute(update(sprintId, null)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("存在しないスプリントを更新したとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundForMissingSprint() {
    assertThatThrownBy(
            () ->
                updateSprintGoalCommandService.execute(
                    update(SnowflakeId.of(999_999_998L), null)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
