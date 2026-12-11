package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Urgent タスクが Sprint に登録されたことを表すイベント（UC-SP-020）。
 *
 * @param taskId 登録されたタスクのID
 * @param sprintId 対象スプリントのID
 * @param title タスクのタイトル
 * @param description タスクの説明（未指定の場合は null）
 * @param registeredBy タスクを登録した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record UrgentTaskRegistered(
    SnowflakeId taskId,
    SnowflakeId sprintId,
    String title,
    @Nullable String description,
    SnowflakeId registeredBy,
    LocalDateTime occurredAt) {}
