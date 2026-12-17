package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@code PriorityDecisionBacklogItemQueryImpl} の単体テスト（UC-PR-004 価値を評価する 前置条件「評価対象の要求項目が存在すること」）。
 *
 * <p>priorityDecision モジュールのポート（PriorityDecisionBacklogItemQuery）を、要求項目（バックログアイテム）の正を持つ
 * requirementBacklog 側で実装する（docs/plans/issue-1019-plan.md D3）。権限の判定に使う所属チームの ID だけを返し、バックログアイテム
 * そのものは渡さない。
 */
@Tag("small")
@DisplayName("PriorityDecisionBacklogItemQueryImplの単体テスト（UC-PR-004）")
class PriorityDecisionBacklogItemQueryImplTest {

  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 9, 0);

  private final BacklogItemRepository backlogItemRepository = mock(BacklogItemRepository.class);
  private final PriorityDecisionBacklogItemQueryImpl query =
      new PriorityDecisionBacklogItemQueryImpl(backlogItemRepository);

  @Test
  @DisplayName("要求項目が存在するとき、所属チームのIDを返す")
  void shouldReturnScrumTeamId() {
    BacklogItem item =
        BacklogItem.builder()
            .id(BACKLOG_ITEM_ID)
            .title("価値を評価する要求項目")
            .creatorName("PO")
            .scrumTeamId(SCRUM_TEAM_ID)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build();
    when(backlogItemRepository.findById(BACKLOG_ITEM_ID)).thenReturn(Optional.of(item));

    assertThat(query.findScrumTeamId(BACKLOG_ITEM_ID)).contains(SCRUM_TEAM_ID);
  }

  @Test
  @DisplayName("要求項目が存在しないとき、空を返す（呼び出し側が404にする）")
  void shouldReturnEmptyWhenMissing() {
    when(backlogItemRepository.findById(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());

    assertThat(query.findScrumTeamId(BACKLOG_ITEM_ID)).isEmpty();
  }
}
