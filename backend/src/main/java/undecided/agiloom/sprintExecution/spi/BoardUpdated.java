package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ボードが更新された（Sprint Backlog項目の状態が移動された）ことを表すイベント（EVT-SP-007、UC-SP-008）。
 *
 * @param sprintBacklogItemId 状態が移動されたSprint Backlog項目のID
 * @param sprintId 対象スプリントのID
 * @param backlogItemId 関連するバックログ項目のID
 * @param oldStatus 移動前の状態
 * @param newStatus 移動後の状態
 * @param updatedBy ボードを更新した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record BoardUpdated(
    SnowflakeId sprintBacklogItemId,
    SnowflakeId sprintId,
    SnowflakeId backlogItemId,
    TaskStatus oldStatus,
    TaskStatus newStatus,
    SnowflakeId updatedBy,
    LocalDateTime occurredAt) {}
