package undecided.agiloom.requirementBacklog.internal;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeHistory;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSprintAssignmentChanged;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatusChanged;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * バックログ項目の変更イベントを受けて、変更履歴を記録するリスナー（UC-BL-020）。
 *
 * <p>ステータス変更とスプリント割当変更を変更履歴テーブルへ追記します。
 */
@Component
class BacklogItemChangeHistoryEventListener {

  private final BacklogItemChangeHistoryRepository changeHistoryRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;

  BacklogItemChangeHistoryEventListener(
      BacklogItemChangeHistoryRepository changeHistoryRepository,
      SnowflakeIdGenerator snowflakeIdGenerator) {
    this.changeHistoryRepository = changeHistoryRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
  }

  @ApplicationModuleListener
  void on(BacklogItemStatusChanged event) {
    changeHistoryRepository.save(
        BacklogItemChangeHistory.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .backlogItemId(event.backlogItemId())
            .changeType(BacklogItemChangeType.STATUS_CHANGE)
            .fromStatus(event.fromStatus())
            .toStatus(event.toStatus())
            .actorEmployeeId(event.actorEmployeeId())
            .occurredAt(event.occurredAt())
            .build());
  }

  @ApplicationModuleListener
  void on(BacklogItemSprintAssignmentChanged event) {
    changeHistoryRepository.save(
        BacklogItemChangeHistory.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .backlogItemId(event.backlogItemId())
            .changeType(BacklogItemChangeType.SPRINT_ASSIGNMENT)
            .previousSprintId(event.previousSprintId())
            .sprintId(event.sprintId())
            .actorEmployeeId(event.actorEmployeeId())
            .occurredAt(event.occurredAt())
            .build());
  }
}
