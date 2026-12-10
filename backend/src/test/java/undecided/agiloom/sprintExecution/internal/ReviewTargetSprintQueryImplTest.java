package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReviewTargetSprintQueryImplの単体テスト（UC-SR-001 前置条件・制約1）")
class ReviewTargetSprintQueryImplTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId TEAM_ID = SnowflakeId.of(2001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);

  @Mock private SprintRepository sprintRepository;

  private ReviewTargetSprintQueryImpl query;

  @BeforeEach
  void setUp() {
    query = new ReviewTargetSprintQueryImpl(sprintRepository);
  }

  private static Sprint sprint(SprintStatus status, @Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3001L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(status)
        .teamId(TEAM_ID)
        .createdAt(NOW)
        .updatedAt(NOW)
        .deletedAt(deletedAt)
        .build();
  }

  @Test
  @DisplayName("完了（COMPLETED）したSprintは、チームIDを持ち終了済みとして返す")
  void shouldReturnEndedForCompletedSprint() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(SprintStatus.COMPLETED, null)));

    Optional<ReviewTargetSprint> result = query.findById(SPRINT_ID);

    assertThat(result).isPresent();
    assertThat(result.get().sprintId()).isEqualTo(SPRINT_ID);
    assertThat(result.get().scrumTeamId()).isEqualTo(TEAM_ID);
    assertThat(result.get().ended()).isTrue();
  }

  @ParameterizedTest(name = "{0} のSprintは終了済みでない")
  @EnumSource(
      value = SprintStatus.class,
      names = {"PLANNED", "ACTIVE", "CANCELLED"})
  @DisplayName("計画中・進行中・中止のSprintは終了済みでないとして返す（中止は終了扱いにしない）")
  void shouldReturnNotEndedForOtherStatuses(SprintStatus status) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(status, null)));

    Optional<ReviewTargetSprint> result = query.findById(SPRINT_ID);

    assertThat(result).isPresent();
    assertThat(result.get().ended()).isFalse();
  }

  @Test
  @DisplayName("論理削除済みのSprintは存在しないものとして空を返す")
  void shouldReturnEmptyForDeletedSprint() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(SprintStatus.COMPLETED, NOW)));

    assertThat(query.findById(SPRINT_ID)).isEmpty();
  }

  @Test
  @DisplayName("存在しないSprintは空を返す")
  void shouldReturnEmptyForMissingSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThat(query.findById(SPRINT_ID)).isEmpty();
  }
}
