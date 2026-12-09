package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 障害が登録されたことを表すイベント（EVT-SP-008、UC-SP-009）。
 *
 * @param impedimentId 登録された障害のID
 * @param sprintId 対象スプリントのID
 * @param title 障害のタイトル
 * @param description 障害の詳細説明（阻害要因）
 * @param impact 影響範囲
 * @param assigneeId 担当者のID（未指定の場合は null）
 * @param createdBy 障害を登録した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record ImpedimentRegistered(
    SnowflakeId impedimentId,
    SnowflakeId sprintId,
    String title,
    String description,
    @Nullable String impact,
    @Nullable SnowflakeId assigneeId,
    SnowflakeId createdBy,
    LocalDateTime occurredAt) {}
