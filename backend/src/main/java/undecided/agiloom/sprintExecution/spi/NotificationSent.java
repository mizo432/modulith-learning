package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 通知が送信されたことを表すイベント（EVT-SP-011、UC-SP-013）。
 *
 * <p>通知先ごとに登録した通知 1 件につき 1 回発行する。外部配信（メール等）は本イベントの購読側の責務とする。
 *
 * @param notificationId 登録した通知のID
 * @param sprintId 対象スプリントのID
 * @param sprintBacklogItemId 通知の対象として選択したSprint Backlog項目のID
 * @param recipientId 通知先の従業員ID
 * @param title 通知タイトル
 * @param content 通知内容
 * @param type 通知種類
 * @param senderId 通知を送信した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record NotificationSent(
    SnowflakeId notificationId,
    SnowflakeId sprintId,
    SnowflakeId sprintBacklogItemId,
    SnowflakeId recipientId,
    String title,
    String content,
    NotificationType type,
    SnowflakeId senderId,
    LocalDateTime occurredAt) {}
