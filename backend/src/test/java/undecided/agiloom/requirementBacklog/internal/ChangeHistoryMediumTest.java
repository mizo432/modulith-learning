package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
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
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeHistory;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSprintAssignmentChanged;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatusChanged;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("変更履歴のDB連携（UC-BL-020）")
class ChangeHistoryMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(824010L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(824020L);
  private static final SnowflakeId OTHER_ITEM_ID = SnowflakeId.of(824021L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(824011L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(824030L);

  @Autowired private BacklogItemChangeHistoryRepository changeHistoryRepository;
  @Autowired private BacklogItemChangeHistoryQueryService queryService;
  @Autowired private SnowflakeIdGenerator snowflakeIdGenerator;
  @Autowired private EntityManager entityManager;

  @Test
  @DisplayName("ステータス変更とスプリント割当変更を行ったとき、変更履歴に2件が永続化され新しい順に参照できること")
  void shouldRecordAndReadHistoryInDescendingOrder() {
    BacklogItemChangeHistoryEventListener listener =
        new BacklogItemChangeHistoryEventListener(changeHistoryRepository, snowflakeIdGenerator);
    listener.on(
        new BacklogItemStatusChanged(
            ITEM_ID,
            TEAM_ID,
            BacklogItemStatus.SUGGESTED,
            BacklogItemStatus.ACCEPTED,
            ACTOR_ID,
            LocalDateTime.of(2026, 12, 1, 10, 0)));
    listener.on(
        new BacklogItemSprintAssignmentChanged(
            ITEM_ID, TEAM_ID, null, SPRINT_ID, ACTOR_ID, LocalDateTime.of(2026, 12, 1, 11, 0)));
    entityManager.flush();
    entityManager.clear();

    List<BacklogItemChangeHistory> histories = queryService.findByBacklogItemId(ITEM_ID);
    assertThat(histories).hasSize(2);
    assertThat(histories.get(0).getChangeType()).isEqualTo(BacklogItemChangeType.SPRINT_ASSIGNMENT);
    assertThat(histories.get(0).getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(histories.get(1).getChangeType()).isEqualTo(BacklogItemChangeType.STATUS_CHANGE);
    assertThat(histories.get(1).getFromStatus()).isEqualTo(BacklogItemStatus.SUGGESTED);
    assertThat(histories.get(1).getToStatus()).isEqualTo(BacklogItemStatus.ACCEPTED);
  }

  @Test
  @DisplayName("履歴がない項目を参照したとき、空のリストが返ること")
  void shouldReturnEmptyForItemWithoutHistory() {
    changeHistoryRepository.save(
        BacklogItemChangeHistory.builder()
            .id(SnowflakeId.of(824900L))
            .backlogItemId(OTHER_ITEM_ID)
            .changeType(BacklogItemChangeType.STATUS_CHANGE)
            .fromStatus(BacklogItemStatus.SUGGESTED)
            .toStatus(BacklogItemStatus.ACCEPTED)
            .actorEmployeeId(ACTOR_ID)
            .occurredAt(LocalDateTime.of(2026, 12, 1, 10, 0))
            .build());

    assertThat(queryService.findByBacklogItemId(ITEM_ID)).isEmpty();
  }

  @Test
  @DisplayName("スプリント割当が解除された履歴を参照したとき、変更後のスプリントIDはnullで返ること")
  void shouldReturnNullSprintIdAfterUnassignment() {
    changeHistoryRepository.save(
        BacklogItemChangeHistory.builder()
            .id(SnowflakeId.of(824901L))
            .backlogItemId(ITEM_ID)
            .changeType(BacklogItemChangeType.SPRINT_ASSIGNMENT)
            .previousSprintId(SPRINT_ID)
            .actorEmployeeId(ACTOR_ID)
            .occurredAt(LocalDateTime.of(2026, 12, 1, 12, 0))
            .build());
    entityManager.flush();
    entityManager.clear();

    List<BacklogItemChangeHistory> histories = queryService.findByBacklogItemId(ITEM_ID);
    assertThat(histories).hasSize(1);
    BacklogItemChangeHistoryResponse response = BacklogItemChangeHistoryResponse.from(histories.get(0));
    assertThat(response.getPreviousSprintId()).isEqualTo(SPRINT_ID);
    assertThat(response.getSprintId()).isNull();
  }
}
