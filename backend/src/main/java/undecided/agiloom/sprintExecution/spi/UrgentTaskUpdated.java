package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Urgent タスクが更新されたことを表すイベント（UC-SP-021）。状態遷移の履歴はこのイベントの発行ログで担保する。
 *
 * @param taskId 更新されたタスクのID
 * @param sprintId 対象スプリントのID
 * @param oldStatus 更新前の状態
 * @param newStatus 更新後の状態
 * @param assigneeIds 更新後の担当者（従業員）のID（担当者なしの場合は空）
 * @param priority 更新後の優先順位（未設定の場合は null）
 * @param completedAt 完了日時（未完了の場合は null）
 * @param updatedBy タスクを更新した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record UrgentTaskUpdated(
    SnowflakeId taskId,
    SnowflakeId sprintId,
    TaskStatus oldStatus,
    TaskStatus newStatus,
    List<SnowflakeId> assigneeIds,
    @Nullable Integer priority,
    @Nullable LocalDateTime completedAt,
    SnowflakeId updatedBy,
    LocalDateTime occurredAt) {}
