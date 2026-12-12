package undecided.agiloom.sprintExecution.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("SprintScopeChangeのテスト（UC-SP-024 Sprint Scope Changeを記録する）")
class SprintScopeChangeTest {

  private static final SnowflakeId ID = SnowflakeId.of(9001L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 10, 0);

  @Test
  @DisplayName("追加を記録したとき、変更種別・対象タスク・対象Sprint・記録者・理由を持ち、記録日時と作成・更新日時は指定日時になる")
  void shouldRecordAdd() {
    SprintScopeChange change =
        SprintScopeChange.record(
            ID, SPRINT_ID, TASK_ID, ScopeChangeType.ADD, "本番障害のため追加", ACTOR_ID, NOW);

    assertThat(change.getId()).isEqualTo(ID);
    assertThat(change.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(change.getTaskId()).isEqualTo(TASK_ID);
    assertThat(change.getChangeType()).isEqualTo(ScopeChangeType.ADD);
    assertThat(change.getReason()).isEqualTo("本番障害のため追加");
    assertThat(change.getChangedBy()).isEqualTo(ACTOR_ID);
    assertThat(change.getChangedAt()).isEqualTo(NOW);
    assertThat(change.getCreatedAt()).isEqualTo(NOW);
    assertThat(change.getUpdatedAt()).isEqualTo(NOW);
    assertThat(change.getVersion()).isNull();
  }

  @Test
  @DisplayName("削除を理由なしで記録したとき、変更種別REMOVE・理由nullとなる（理由は任意）")
  void shouldRecordRemoveWithoutReason() {
    SprintScopeChange change =
        SprintScopeChange.record(
            ID, SPRINT_ID, TASK_ID, ScopeChangeType.REMOVE, null, ACTOR_ID, NOW);

    assertThat(change.getChangeType()).isEqualTo(ScopeChangeType.REMOVE);
    assertThat(change.getReason()).isNull();
  }
}
