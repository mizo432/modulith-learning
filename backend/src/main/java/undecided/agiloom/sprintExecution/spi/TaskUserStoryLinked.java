package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * タスクが User Story と関連付けられたことを表すイベント（UC-SP-023）。関連の変更履歴はこのイベントの発行ログで担保する。
 *
 * @param taskId 関連付けたタスクのID
 * @param sprintId 対象スプリントのID
 * @param backlogItemId 関連付けた User Story のID
 * @param previousBacklogItemId 直前に関連していた User Story のID（関連がなかった場合は null）
 * @param linkedBy 関連付けた従業員のID
 * @param occurredAt イベントの発生日時
 */
public record TaskUserStoryLinked(
    SnowflakeId taskId,
    SnowflakeId sprintId,
    SnowflakeId backlogItemId,
    @Nullable SnowflakeId previousBacklogItemId,
    SnowflakeId linkedBy,
    LocalDateTime occurredAt) {}
