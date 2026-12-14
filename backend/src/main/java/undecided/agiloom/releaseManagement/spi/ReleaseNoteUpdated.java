package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-004「リリースノートが更新された」（UC-AD-005 後置条件）。
 *
 * <p>EVT 属性一覧の「更新内容」は、更新後の変更内容・既知の問題・アップグレード手順の 3 項目として持つ。リリース名・対象バージョンは、
 * 更新した時点のリリース計画の値を持つ（docs/plans/issue-778-plan.md C1・C4）。
 *
 * @param releaseNoteId 更新したリリースノートの ID
 * @param releasePlanId 対象のリリース計画の ID
 * @param productId リリース計画のプロダクトの ID
 * @param releaseName リリース名
 * @param targetVersion 対象バージョン
 * @param changes 更新後の変更内容
 * @param knownIssues 更新後の既知の問題（任意）
 * @param upgradeInstructions 更新後のアップグレード手順（任意）
 * @param updatedBy 更新した従業員の ID（PO または開発者）
 * @param updatedAt 更新日時
 */
public record ReleaseNoteUpdated(
    SnowflakeId releaseNoteId,
    SnowflakeId releasePlanId,
    SnowflakeId productId,
    String releaseName,
    String targetVersion,
    String changes,
    @Nullable String knownIssues,
    @Nullable String upgradeInstructions,
    SnowflakeId updatedBy,
    LocalDateTime updatedAt) {}
