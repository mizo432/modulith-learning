package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * アクティビティが記録されたことを表すイベント（EVT-SP-016、UC-SP-008）。
 *
 * @param activityId 記録されたアクティビティのID
 * @param sprintId 対象スプリントのID
 * @param actorId アクティビティを実行した従業員のID
 * @param activityType アクティビティの種類
 * @param description アクティビティの説明（未指定の場合は null）
 * @param targetItemId 対象となるSprint Backlog項目のID（無い場合は null）
 * @param occurredAt イベントの発生日時
 */
public record ActivityRecorded(
    SnowflakeId activityId,
    SnowflakeId sprintId,
    SnowflakeId actorId,
    ActivityType activityType,
    @Nullable String description,
    @Nullable SnowflakeId targetItemId,
    LocalDateTime occurredAt) {}
