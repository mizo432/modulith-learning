package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.sprintExecution.internal.SprintGoalRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintGoalQueryServiceのテスト（UC-SR-001 基本フロー3 Sprint Goalを確認する）")
class SprintGoalQueryServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 10, 0);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintGoalRepository sprintGoalRepository;

  private SprintGoalQueryService service;

  @BeforeEach
  void setUp() {
    service = new SprintGoalQueryService(sprintRepository, sprintGoalRepository);
  }

  private static Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3001L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.COMPLETED)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(NOW)
        .updatedAt(NOW)
        .deletedAt(deletedAt)
        .build();
  }

  private static SprintGoal goal() {
    return SprintGoal.create(
        SnowflakeId.of(5001L), SPRINT_ID, "ログイン機能を完成させる", null, NOW, NOW, null);
  }

  @Test
  @DisplayName("Sprintが存在しGoalが設定済みのとき、そのGoalを返す")
  void shouldReturnGoalOfSprint() {
    SprintGoal goal = goal();
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintGoalRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(goal));

    assertThat(service.findBySprintId(SPRINT_ID)).containsSame(goal);
  }

  @Test
  @DisplayName("Sprintが存在しGoalが未設定のとき、空を返す")
  void shouldReturnEmptyWhenGoalNotSet() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintGoalRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThat(service.findBySprintId(SPRINT_ID)).isEmpty();
  }

  @Test
  @DisplayName("Sprintが存在しないとき、EntityNotFoundExceptionとなりGoalを参照しない")
  void shouldThrowWhenSprintNotFound() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.findBySprintId(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(sprintGoalRepository);
  }

  @Test
  @DisplayName("Sprintが論理削除済みのとき、EntityNotFoundExceptionとなりGoalを参照しない")
  void shouldThrowWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(NOW)));

    assertThatThrownBy(() -> service.findBySprintId(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(sprintGoalRepository);
  }
}
