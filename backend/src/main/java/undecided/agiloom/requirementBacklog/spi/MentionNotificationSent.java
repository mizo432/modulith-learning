package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * コメントでメンションされたユーザーへ通知が送信されたことを示すドメインイベント（EVT-BL-013）。
 *
 * <p>通知モジュール（NT）がこのイベントを受信し、メンション先（投稿者除く）へ通知を作成する。
 *
 * @param backlogItemId バックログアイテムID
 * @param commentId メンションを含むコメントID
 * @param authorEmployeeId コメントを投稿した従業員ID（操作者）
 * @param authorName コメントを投稿した従業員名
 * @param mentionedEmployeeIds メンション先の従業員ID一覧（重複除去済み）
 * @param occurredAt 発生日時
 */
public record MentionNotificationSent(
    SnowflakeId backlogItemId,
    SnowflakeId commentId,
    SnowflakeId authorEmployeeId,
    String authorName,
    List<SnowflakeId> mentionedEmployeeIds,
    LocalDateTime occurredAt) {}
