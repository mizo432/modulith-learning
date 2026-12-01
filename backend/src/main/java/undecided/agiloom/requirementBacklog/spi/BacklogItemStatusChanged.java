package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログアイテムの状態遷移イベント。
 *
 * <p>状態遷移の履歴は、requirementBacklog の BacklogItemChangeHistoryEventListener が
 * このイベントを受けて変更履歴テーブルへ記録することで担保します（Issue #824）。
 * Issue #572 では Spring Modulith のイベント発行ログ（JDBC）で担保する決定でしたが、
 * 本イベントにはリスナーが無く発行ログに行が作られないため、方式を変更しました。
 * 他事業領域が状態を必要とする場合は、このイベントを受けて自領域のサブセットを保持します。
 *
 * @param backlogItemId バックログアイテムID
 * @param scrumTeamId 所属するスクラムチームID
 * @param fromStatus 遷移前の状態
 * @param toStatus 遷移後の状態
 * @param actorEmployeeId 状態を変更した従業員ID（SMまたはPO）
 * @param occurredAt 発生日時
 */
public record BacklogItemStatusChanged(
    SnowflakeId backlogItemId,
    SnowflakeId scrumTeamId,
    BacklogItemStatus fromStatus,
    BacklogItemStatus toStatus,
    SnowflakeId actorEmployeeId,
    LocalDateTime occurredAt) {}
