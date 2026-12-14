package undecided.agiloom.releaseManagement.internal;

import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノート更新コマンド（UC-AD-005）。
 *
 * @param releasePlanId 更新するリリースノートが属するリリース計画の ID
 * @param changes 変更内容
 * @param knownIssues 既知の問題（任意）
 * @param upgradeInstructions アップグレード手順（任意）
 * @param actorEmployeeId 更新を操作した従業員の ID（PO または開発者であることを検証する）
 */
record UpdateReleaseNoteCommand(
    SnowflakeId releasePlanId,
    String changes,
    @Nullable String knownIssues,
    @Nullable String upgradeInstructions,
    SnowflakeId actorEmployeeId) {}
