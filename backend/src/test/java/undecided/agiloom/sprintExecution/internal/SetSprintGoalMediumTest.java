package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import undecided.agiloom.sprintExecution.internal.query.SprintGoalQueryService;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.agiloom.sprintExecution.spi.SprintGoalSet;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, SetSprintGoalMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Sprint Goal設定の統合テスト（UC-SP-004）")
class SetSprintGoalMediumTest {

  static final List<SprintGoalSet> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    SprintGoalSetRecorder sprintGoalSetRecorder() {
      return new SprintGoalSetRecorder();
    }
  }

  static class SprintGoalSetRecorder {
    @EventListener
    void on(SprintGoalSet event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private SetSprintGoalCommandService setSprintGoalCommandService;
  @Autowired private SprintGoalQueryService sprintGoalQueryService;
  @Autowired private SprintGoalRepository sprintGoalRepository;
  @Autowired private SprintRepository sprintRepository;

  private long nextSprintId = 910_000L;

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

  private SetSprintGoalCommand command(SnowflakeId sprintId) {
    return SetSprintGoalCommand.builder()
        .sprintId(sprintId)
        .goalDescription("ログイン機能を完成させる")
        .relatedItems("PBI-1, PBI-2")
        .build();
  }

  @Test
  @DisplayName("Sprint Goalを設定したとき、DBに保存され参照できる")
  void shouldPersistAndFindSprintGoal() {
    SnowflakeId sprintId = createSprint();

    SnowflakeId id = setSprintGoalCommandService.execute(command(sprintId));

    SprintGoal found = sprintGoalQueryService.findById(id).orElseThrow();
    assertThat(found.getSprintId()).isEqualTo(sprintId);
    assertThat(found.getGoalDescription()).isEqualTo("ログイン機能を完成させる");
    assertThat(found.getRelatedItems()).isEqualTo("PBI-1, PBI-2");
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
    assertThat(sprintGoalRepository.findBySprintId(sprintId)).contains(found);
  }

  @Test
  @DisplayName("Sprint Goalを設定したとき、SprintGoalSetイベントが発行される")
  void shouldPublishSprintGoalSet() {
    SnowflakeId sprintId = createSprint();

    SnowflakeId id = setSprintGoalCommandService.execute(command(sprintId));

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).sprintGoalId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).sprintId()).isEqualTo(sprintId);
    assertThat(RECORDED_EVENTS.get(0).goalDescription()).isEqualTo("ログイン機能を完成させる");
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("同じスプリントに2回設定したとき、IllegalStateExceptionとなる")
  void shouldRejectSecondGoalForSameSprint() {
    SnowflakeId sprintId = createSprint();
    setSprintGoalCommandService.execute(command(sprintId));

    assertThatThrownBy(() -> setSprintGoalCommandService.execute(command(sprintId)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("存在しないスプリントに設定したとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundForMissingSprint() {
    assertThatThrownBy(
            () -> setSprintGoalCommandService.execute(command(SnowflakeId.of(999_999_999L))))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
