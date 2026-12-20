package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位を計算する要求項目の照会（{@link PriorityDecisionBacklogItemQuery#findBacklogItemIdsToPrioritize}、UC-PR-008）の、実際の DB
 * での統合テスト。
 *
 * <p>DONE の要求項目は DB の条件で除外して取得しないこと（{@link BacklogItemRepository#findByScrumTeamIdAndStatusNot}）と、ポートが
 * チームの DONE 以外の要求項目の ID を昇順で返し、該当がなければ空の一覧を返すことを、Testcontainers の PostgreSQL で確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("優先順位を計算する要求項目の照会のDB連携（UC-PR-008）")
class PriorityDecisionBacklogItemQueryMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(5_100_900L);
  private static final SnowflakeId OTHER_TEAM_ID = SnowflakeId.of(5_100_901L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 19, 9, 0);

  @Autowired private PriorityDecisionBacklogItemQuery query;
  @Autowired private BacklogItemRepository backlogItemRepository;

  private BacklogItem save(long id, SnowflakeId scrumTeamId, BacklogItemStatus status) {
    return backlogItemRepository.save(
        BacklogItem.builder()
            .id(SnowflakeId.of(id))
            .title("優先順位を計算する要求項目" + id)
            .creatorName("PO")
            .scrumTeamId(scrumTeamId)
            .status(status)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build());
  }

  @Test
  @DisplayName("DONEを除く照会は、チームのDONE以外のすべての状態の行を返し、DONEの行と別チームの行を返さない")
  void repositoryShouldExcludeDoneAndOtherTeamsInQuery() {
    long id = 5_100_100L;
    for (BacklogItemStatus status : BacklogItemStatus.values()) {
      save(id++, TEAM_ID, status);
    }
    save(id, OTHER_TEAM_ID, BacklogItemStatus.READY);

    List<BacklogItem> found =
        backlogItemRepository.findByScrumTeamIdAndStatusNot(TEAM_ID, BacklogItemStatus.DONE);

    assertThat(found).extracting(BacklogItem::getScrumTeamId).containsOnly(TEAM_ID);
    assertThat(found)
        .extracting(BacklogItem::getStatus)
        .containsExactlyInAnyOrderElementsOf(
            Arrays.stream(BacklogItemStatus.values())
                .filter(status -> status != BacklogItemStatus.DONE)
                .toList());
  }

  @Test
  @DisplayName("チームのDONE以外の要求項目のIDを、登録の順ではなくIDの昇順で返し、DONEと別チームの要求項目を含めない")
  void shouldReturnNotDoneItemIdsOfTeamInIdOrder() {
    save(5_100_003L, TEAM_ID, BacklogItemStatus.READY);
    save(5_100_005L, TEAM_ID, BacklogItemStatus.DONE);
    save(5_100_001L, TEAM_ID, BacklogItemStatus.SUGGESTED);
    save(5_100_004L, TEAM_ID, BacklogItemStatus.IN_PROGRESS);
    save(5_100_002L, TEAM_ID, BacklogItemStatus.FROZEN);
    save(5_100_006L, OTHER_TEAM_ID, BacklogItemStatus.READY);

    assertThat(query.findBacklogItemIdsToPrioritize(TEAM_ID))
        .containsExactly(
            SnowflakeId.of(5_100_001L),
            SnowflakeId.of(5_100_002L),
            SnowflakeId.of(5_100_003L),
            SnowflakeId.of(5_100_004L));
  }

  @Test
  @DisplayName("チームの要求項目がDONEだけのとき、空の一覧を返す")
  void shouldReturnEmptyListWhenOnlyDoneItems() {
    save(5_100_201L, TEAM_ID, BacklogItemStatus.DONE);

    assertThat(query.findBacklogItemIdsToPrioritize(TEAM_ID)).isEmpty();
  }

  @Test
  @DisplayName("チームに要求項目がないとき、空の一覧を返す")
  void shouldReturnEmptyListWhenNoItems() {
    assertThat(query.findBacklogItemIdsToPrioritize(TEAM_ID)).isEmpty();
  }
}
