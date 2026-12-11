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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoal;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReviewSprintGoalQueryImplの単体テスト（UC-SR-005 基本フロー2 Sprint Goalの照会）")
class ReviewSprintGoalQueryImplTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId GOAL_ID = SnowflakeId.of(4001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);

  @Mock private SprintGoalRepository sprintGoalRepository;

  private ReviewSprintGoalQueryImpl query;

  @BeforeEach
  void setUp() {
    query = new ReviewSprintGoalQueryImpl(sprintGoalRepository);
  }

  private static SprintGoal goal(@Nullable LocalDateTime deletedAt) {
    return SprintGoal.create(
        GOAL_ID, SPRINT_ID, "検索機能をリリースできる状態にする", "PBI-1", NOW, NOW, deletedAt);
  }

  @Test
  @DisplayName("Sprint Goalが設定されているとき、Sprint Goal IDと目的を返す")
  void shouldReturnGoalWhenSet() {
    when(sprintGoalRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(goal(null)));

    Optional<ReviewSprintGoal> result = query.findBySprintId(SPRINT_ID);

    assertThat(result)
        .hasValueSatisfying(
            found -> {
              assertThat(found.sprintGoalId()).isEqualTo(GOAL_ID);
              assertThat(found.goalDescription()).isEqualTo("検索機能をリリースできる状態にする");
            });
  }

  @Test
  @DisplayName("Sprint Goalが未設定のとき、空を返す（INF-SR-01 Sprint Goalは任意）")
  void shouldReturnEmptyWhenNotSet() {
    when(sprintGoalRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThat(query.findBySprintId(SPRINT_ID)).isEmpty();
  }

  @Test
  @DisplayName("Sprint Goalが論理削除済みのとき、未設定と同じく空を返す")
  void shouldReturnEmptyWhenDeleted() {
    when(sprintGoalRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(goal(NOW)));

    assertThat(query.findBySprintId(SPRINT_ID)).isEmpty();
  }
}
