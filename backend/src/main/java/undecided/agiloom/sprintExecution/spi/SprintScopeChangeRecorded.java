package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint 範囲の変更が記録されたことを表すイベント（UC-SP-024）。
 *
 * @param scopeChangeId 記録のID
 * @param sprintId 対象スプリントのID
 * @param taskId 対象タスクのID
 * @param changeType 変更種別
 * @param reason 理由（未指定の場合は null）
 * @param changedBy 記録した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record SprintScopeChangeRecorded(
    SnowflakeId scopeChangeId,
    SnowflakeId sprintId,
    SnowflakeId taskId,
    ScopeChangeType changeType,
    @Nullable String reason,
    SnowflakeId changedBy,
    LocalDateTime occurredAt) {}
