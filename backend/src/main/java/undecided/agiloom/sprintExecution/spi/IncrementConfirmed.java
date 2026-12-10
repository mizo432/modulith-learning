package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * インクリメントが完成確認されたことを表すイベント（EVT-SP-012、UC-SP-015）。
 *
 * @param sprintBacklogItemId 完成確認されたSprint Backlog項目のID
 * @param sprintId 対象スプリントのID
 * @param backlogItemId 関連するバックログ項目のID
 * @param confirmedBy 完成確認した従業員のID
 * @param confirmationNotes 確認時の備考（未指定の場合は null）
 * @param occurredAt イベントの発生日時
 */
public record IncrementConfirmed(
    SnowflakeId sprintBacklogItemId,
    SnowflakeId sprintId,
    SnowflakeId backlogItemId,
    SnowflakeId confirmedBy,
    @Nullable String confirmationNotes,
    LocalDateTime occurredAt) {

  /** 確認時の備考（confirmation_notes）の最大文字数（EVT-SP-012 イベント属性一覧）。 */
  public static final int CONFIRMATION_NOTES_MAX_LENGTH = 1000;
}
