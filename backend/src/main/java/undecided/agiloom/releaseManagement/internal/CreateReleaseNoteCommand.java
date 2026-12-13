package undecided.agiloom.releaseManagement.internal;

import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノート作成コマンド（UC-AD-004）。
 *
 * @param releasePlanId 対象のリリース計画の ID
 * @param changes 変更内容
 * @param knownIssues 既知の問題（任意）
 * @param upgradeInstructions アップグレード手順（任意）
 * @param actorEmployeeId 作成を操作した従業員の ID（PO または開発者であることを検証する）
 */
record CreateReleaseNoteCommand(
    SnowflakeId releasePlanId,
    String changes,
    @Nullable String knownIssues,
    @Nullable String upgradeInstructions,
    SnowflakeId actorEmployeeId) {}
