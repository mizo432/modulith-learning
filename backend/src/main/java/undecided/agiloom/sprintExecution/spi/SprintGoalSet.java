package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Goalが設定されたことを表すイベント（EVT-SP-003、UC-SP-004）。
 *
 * <p>設定者（created_by）は、認証ユーザーをサービスへ渡す仕組みが未整備のため持たない（Issue #1064 計画 判断6）。
 *
 * @param sprintGoalId 設定されたSprint GoalのID
 * @param sprintId 対象スプリントのID
 * @param goalDescription スプリントの目的
 * @param relatedItems 関連項目（未指定の場合は null）
 * @param occurredAt イベントの発生日時
 */
public record SprintGoalSet(
    SnowflakeId sprintGoalId,
    SnowflakeId sprintId,
    String goalDescription,
    @Nullable String relatedItems,
    LocalDateTime occurredAt) {}
