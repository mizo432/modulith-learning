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
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprint;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@code RetrospectiveTargetSprintQueryImpl} の単体テスト（UC-AD-017 前置条件「スプリントが既に存在すること」）。
 *
 * <p>論理削除済みのスプリントは存在しないものとして扱う（ReviewTargetSprintQueryImpl と同じ扱い、docs/plans/issue-790-plan.md）。
 * 権限の判定に使うため、スプリントのプロダクト ID を返す。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RetrospectiveTargetSprintQueryImplの単体テスト（UC-AD-017 前置条件）")
class RetrospectiveTargetSprintQueryImplTest {

  // スプリント ID・プロダクト ID・チーム ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId TEAM_ID = SnowflakeId.of(2001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);

  @Mock private SprintRepository sprintRepository;

  private RetrospectiveTargetSprintQueryImpl query;

  @BeforeEach
  void setUp() {
    query = new RetrospectiveTargetSprintQueryImpl(sprintRepository);
  }

  private static Sprint sprint(SprintStatus status, @Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(PRODUCT_ID)
        .sprintNumber(1)
        .title("Sprint 1")
        .status(status)
        .teamId(TEAM_ID)
        .createdAt(NOW)
        .updatedAt(NOW)
        .deletedAt(deletedAt)
        .build();
  }

  @ParameterizedTest(name = "{0} のSprintはスプリントIDとプロダクトIDを返す")
  @EnumSource(SprintStatus.class)
  @DisplayName("未削除のSprintは、状態によらずスプリントIDとプロダクトIDを返す（UCの前置条件は存在だけを求める）")
  void shouldReturnSprintAndProductIds(SprintStatus status) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(status, null)));

    Optional<RetrospectiveTargetSprint> result = query.findById(SPRINT_ID);

    assertThat(result).isPresent();
    assertThat(result.get().sprintId()).isEqualTo(SPRINT_ID);
    assertThat(result.get().productId()).isEqualTo(PRODUCT_ID);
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
