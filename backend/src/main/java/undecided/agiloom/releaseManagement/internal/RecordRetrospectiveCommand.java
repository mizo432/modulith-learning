package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブ記録コマンド（UC-AD-017）。
 *
 * @param sprintId 対象のスプリントの ID
 * @param heldAt 開催日時
 * @param keep Keep（任意。null または空白なら未入力）
 * @param problem Problem（任意。null または空白なら未入力）
 * @param tryItem Try（任意。改善アクションの入力。null または空白なら未入力）
 * @param participantCount 参加者数（任意）
 * @param actorEmployeeId 記録を操作した従業員の ID（SM または開発者であることを検証する）
 */
record RecordRetrospectiveCommand(
    SnowflakeId sprintId,
    LocalDateTime heldAt,
    @Nullable String keep,
    @Nullable String problem,
    @Nullable String tryItem,
    @Nullable Integer participantCount,
    SnowflakeId actorEmployeeId) {}
