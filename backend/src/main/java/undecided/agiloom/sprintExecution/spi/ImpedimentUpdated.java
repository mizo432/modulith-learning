package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 障害が更新されたことを表すイベント（EVT-SP-009、UC-SP-010）。
 *
 * @param impedimentId 更新された障害のID
 * @param sprintId 対象スプリントのID
 * @param status 更新後の状態（解消状況）
 * @param assigneeId 更新後の担当者のID（未割り当ての場合は null）
 * @param resolvedAt 解消日時（未解消の場合は null）
 * @param updatedBy 障害を更新した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record ImpedimentUpdated(
    SnowflakeId impedimentId,
    SnowflakeId sprintId,
    ImpedimentStatus status,
    @Nullable SnowflakeId assigneeId,
    @Nullable LocalDateTime resolvedAt,
    SnowflakeId updatedBy,
    LocalDateTime occurredAt) {}
