package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDateTime;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノートのレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id リリースノートの ID
 * @param releasePlanId 対象のリリース計画の ID
 * @param changes 変更内容
 * @param knownIssues 既知の問題（未入力なら null）
 * @param upgradeInstructions アップグレード手順（未入力なら null）
 * @param status 状態（コード値）
 * @param publishedAt 公開日時（未公開なら null）
 * @param createdBy 作成者（従業員の ID）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record ReleaseNoteResponse(
    String id,
    String releasePlanId,
    String changes,
    @Nullable String knownIssues,
    @Nullable String upgradeInstructions,
    ReleaseNoteStatus status,
    @Nullable LocalDateTime publishedAt,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static ReleaseNoteResponse from(ReleaseNote note) {
    return new ReleaseNoteResponse(
        idString(note.getId()),
        idString(note.getReleasePlanId()),
        note.getChanges(),
        note.getKnownIssues(),
        note.getUpgradeInstructions(),
        note.getStatus(),
        note.getPublishedAt(),
        idString(note.getCreatedBy()),
        note.getCreatedAt(),
        note.getUpdatedAt());
  }

  /** ID を応答用の文字列にする（JavaScript の Number 精度対策）。 */
  private static String idString(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
