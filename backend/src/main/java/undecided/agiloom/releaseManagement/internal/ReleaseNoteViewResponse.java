package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;

/**
 * 参照（UC-AD-006）で返すリリースノートのレスポンス。INF-AD-02 の必須属性であるリリース名とバージョンを、対象のリリース計画から
 * 得て含める。作成・更新の応答（{@link ReleaseNoteResponse}）は変えない。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id リリースノートの ID
 * @param releasePlanId 対象のリリース計画の ID
 * @param releaseName リリース名（リリース計画の名前）
 * @param targetVersion バージョン（リリース計画の対象バージョン）
 * @param changes 変更内容
 * @param knownIssues 既知の問題（未入力なら null）
 * @param upgradeInstructions アップグレード手順（未入力なら null）
 * @param status 状態（コード値）
 * @param publishedAt 公開日時（未公開なら null）
 * @param createdBy 作成者（従業員の ID）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record ReleaseNoteViewResponse(
    String id,
    String releasePlanId,
    String releaseName,
    String targetVersion,
    String changes,
    @Nullable String knownIssues,
    @Nullable String upgradeInstructions,
    ReleaseNoteStatus status,
    @Nullable LocalDateTime publishedAt,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static ReleaseNoteViewResponse from(ReleaseNoteView view) {
    ReleaseNote note = view.note();
    ReleasePlan plan = view.plan();
    return new ReleaseNoteViewResponse(
        ResponseIds.of(note.getId()),
        ResponseIds.of(note.getReleasePlanId()),
        plan.getName(),
        plan.getTargetVersion(),
        note.getChanges(),
        note.getKnownIssues(),
        note.getUpgradeInstructions(),
        note.getStatus(),
        note.getPublishedAt(),
        ResponseIds.of(note.getCreatedBy()),
        note.getCreatedAt(),
        note.getUpdatedAt());
  }
}
