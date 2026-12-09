package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Goalが更新されたことを表すイベント（EVT-SP-004、UC-SP-005）。
 *
 * <p>属性は設定イベント {@link SprintGoalSet} に揃える。更新者（updated_by）は、認証ユーザーをサービスへ渡す仕組みが
 * 未整備のため持たない（Issue #1065 計画）。
 *
 * @param sprintGoalId 更新されたSprint GoalのID
 * @param sprintId 対象スプリントのID
 * @param goalDescription 更新後のスプリントの目的
 * @param relatedItems 更新後の関連項目（未指定の場合は null）
 * @param occurredAt イベントの発生日時
 */
public record SprintGoalUpdated(
    SnowflakeId sprintGoalId,
    SnowflakeId sprintId,
    String goalDescription,
    @Nullable String relatedItems,
    LocalDateTime occurredAt) {}
