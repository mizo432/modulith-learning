package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-003「リリースノートが作成された」（UC-AD-004 後置条件）。
 *
 * <p>リリース名・対象バージョンは、作成した時点のリリース計画の値を持つ（docs/plans/issue-777-plan.md N3）。
 *
 * @param releaseNoteId 登録したリリースノートの ID
 * @param releasePlanId 対象のリリース計画の ID
 * @param productId リリース計画のプロダクトの ID
 * @param releaseName リリース名
 * @param targetVersion 対象バージョン
 * @param changes 変更内容
 * @param knownIssues 既知の問題（任意）
 * @param upgradeInstructions アップグレード手順（任意）
 * @param createdBy 作成した従業員の ID（PO または開発者）
 * @param createdAt 作成日時
 */
public record ReleaseNoteCreated(
    SnowflakeId releaseNoteId,
    SnowflakeId releasePlanId,
    SnowflakeId productId,
    String releaseName,
    String targetVersion,
    String changes,
    @Nullable String knownIssues,
    @Nullable String upgradeInstructions,
    SnowflakeId createdBy,
    LocalDateTime createdAt) {}
