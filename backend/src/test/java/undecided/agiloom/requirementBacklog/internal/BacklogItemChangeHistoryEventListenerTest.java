package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeHistory;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSprintAssignmentChanged;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatusChanged;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BacklogItemChangeHistoryEventListenerTest {

  private static final SnowflakeId ITEM_ID = SnowflakeId.of(1L);
  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(300L);
  private static final SnowflakeId HISTORY_ID = SnowflakeId.of(900L);
  private static final SnowflakeId PREVIOUS_SPRINT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(501L);
  private static final LocalDateTime OCCURRED_AT = LocalDateTime.of(2026, 12, 1, 21, 30);

  @Mock private BacklogItemChangeHistoryRepository changeHistoryRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  private BacklogItemChangeHistoryEventListener listener() {
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(HISTORY_ID);
    return new BacklogItemChangeHistoryEventListener(changeHistoryRepository, snowflakeIdGenerator);
  }

  private BacklogItemChangeHistory captureSaved() {
    ArgumentCaptor<BacklogItemChangeHistory> captor =
        ArgumentCaptor.forClass(BacklogItemChangeHistory.class);
    verify(changeHistoryRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  void ステータス変更イベントが発行されたときSTATUS_CHANGEの履歴が記録される() {
    listener()
        .on(
            new BacklogItemStatusChanged(
                ITEM_ID,
                TEAM_ID,
                BacklogItemStatus.SUGGESTED,
                BacklogItemStatus.ACCEPTED,
                ACTOR_ID,
                OCCURRED_AT));

    BacklogItemChangeHistory saved = captureSaved();
    assertThat(saved.getId()).isEqualTo(HISTORY_ID);
    assertThat(saved.getBacklogItemId()).isEqualTo(ITEM_ID);
    assertThat(saved.getChangeType()).isEqualTo(BacklogItemChangeType.STATUS_CHANGE);
    assertThat(saved.getFromStatus()).isEqualTo(BacklogItemStatus.SUGGESTED);
    assertThat(saved.getToStatus()).isEqualTo(BacklogItemStatus.ACCEPTED);
    assertThat(saved.getActorEmployeeId()).isEqualTo(ACTOR_ID);
    assertThat(saved.getOccurredAt()).isEqualTo(OCCURRED_AT);
  }

  @Test
  void スプリント割当変更イベントが発行されたときSPRINT_ASSIGNMENTの履歴が記録される() {
    listener()
        .on(
            new BacklogItemSprintAssignmentChanged(
                ITEM_ID, TEAM_ID, PREVIOUS_SPRINT_ID, SPRINT_ID, ACTOR_ID, OCCURRED_AT));

    BacklogItemChangeHistory saved = captureSaved();
    assertThat(saved.getId()).isEqualTo(HISTORY_ID);
    assertThat(saved.getBacklogItemId()).isEqualTo(ITEM_ID);
    assertThat(saved.getChangeType()).isEqualTo(BacklogItemChangeType.SPRINT_ASSIGNMENT);
    assertThat(saved.getPreviousSprintId()).isEqualTo(PREVIOUS_SPRINT_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getFromStatus()).isNull();
    assertThat(saved.getToStatus()).isNull();
    assertThat(saved.getActorEmployeeId()).isEqualTo(ACTOR_ID);
    assertThat(saved.getOccurredAt()).isEqualTo(OCCURRED_AT);
  }

  @Test
  void スプリント割当が解除されたとき変更後のスプリントIDはnullで記録される() {
    listener()
        .on(
            new BacklogItemSprintAssignmentChanged(
                ITEM_ID, TEAM_ID, PREVIOUS_SPRINT_ID, null, ACTOR_ID, OCCURRED_AT));

    BacklogItemChangeHistory saved = captureSaved();
    assertThat(saved.getChangeType()).isEqualTo(BacklogItemChangeType.SPRINT_ASSIGNMENT);
    assertThat(saved.getPreviousSprintId()).isEqualTo(PREVIOUS_SPRINT_ID);
    assertThat(saved.getSprintId()).isNull();
  }
}
