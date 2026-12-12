package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * タスクと User Story の関連が解除されたことを表すイベント（UC-SP-023）。関連の変更履歴はこのイベントの発行ログで担保する。
 *
 * @param taskId 関連を解除したタスクのID
 * @param sprintId 対象スプリントのID
 * @param backlogItemId 解除する前に関連していた User Story のID
 * @param unlinkedBy 関連を解除した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record TaskUserStoryUnlinked(
    SnowflakeId taskId,
    SnowflakeId sprintId,
    SnowflakeId backlogItemId,
    SnowflakeId unlinkedBy,
    LocalDateTime occurredAt) {}
