package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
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

  private static BacklogItem itemOfTeam(long id, BacklogItemStatus status) {
    return BacklogItem.builder()
        .id(SnowflakeId.of(id))
        .title("優先順位を計算する要求項目" + id)
        .creatorName("PO")
        .scrumTeamId(SCRUM_TEAM_ID)
        .status(status)
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  @Test
  @DisplayName("チームの計算対象として、DONEを除く条件でリポジトリから取得した要求項目のIDを、IDの昇順で返す（UC-PR-008、docs/plans/issue-1023-plan.md M3・D4）")
  void shouldReturnNotDoneItemIdsInIdOrder() {
    when(backlogItemRepository.findByScrumTeamIdAndStatusNot(SCRUM_TEAM_ID, BacklogItemStatus.DONE))
        .thenReturn(
            List.of(
                itemOfTeam(5003L, BacklogItemStatus.READY),
                itemOfTeam(5001L, BacklogItemStatus.SUGGESTED),
                itemOfTeam(5004L, BacklogItemStatus.IN_PROGRESS),
                itemOfTeam(5002L, BacklogItemStatus.FROZEN)));

    assertThat(query.findBacklogItemIdsToPrioritize(SCRUM_TEAM_ID))
        .containsExactly(
            SnowflakeId.of(5001L), SnowflakeId.of(5002L), SnowflakeId.of(5003L), SnowflakeId.of(5004L));
  }

  @Test
  @DisplayName("DONEの除外はDBの条件で行い、チームの全件を取得する照会（findByScrumTeamId）を使わない（DONEの行を取得しない）")
  void shouldExcludeDoneInQueryWithoutLoadingAllItemsOfTeam() {
    when(backlogItemRepository.findByScrumTeamIdAndStatusNot(SCRUM_TEAM_ID, BacklogItemStatus.DONE))
        .thenReturn(List.of(itemOfTeam(6001L, BacklogItemStatus.READY)));

    query.findBacklogItemIdsToPrioritize(SCRUM_TEAM_ID);

    verify(backlogItemRepository)
        .findByScrumTeamIdAndStatusNot(SCRUM_TEAM_ID, BacklogItemStatus.DONE);
    verify(backlogItemRepository, never()).findByScrumTeamId(any());
  }

  @Test
  @DisplayName("チームにDONE以外の要求項目がないとき、空の一覧を返す")
  void shouldReturnEmptyListWhenNoItems() {
    when(backlogItemRepository.findByScrumTeamIdAndStatusNot(SCRUM_TEAM_ID, BacklogItemStatus.DONE))
        .thenReturn(List.of());

    assertThat(query.findBacklogItemIdsToPrioritize(SCRUM_TEAM_ID)).isEmpty();
  }
}
