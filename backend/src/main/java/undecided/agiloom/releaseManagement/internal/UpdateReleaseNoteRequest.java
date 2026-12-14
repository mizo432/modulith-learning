package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;

/** リリースノート更新リクエスト（UC-AD-005 基本フロー4）。すべての項目を置き換える。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class UpdateReleaseNoteRequest {

  /** 更新する従業員の ID（必須。計画が属するプロダクトの PO または開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 変更内容（必須、UC-AD-005 制約1・制約2）。 */
  @NotBlank
  @Size(max = ReleaseNote.CHANGES_MAX_LENGTH)
  private @Nullable String changes;

  /** 既知の問題（任意、INF-AD-02）。省略・空白だけの場合は未入力として扱い、既存の値は消える。 */
  @Size(max = ReleaseNote.KNOWN_ISSUES_MAX_LENGTH)
  private @Nullable String knownIssues;

  /** アップグレード手順（任意、INF-AD-02）。省略・空白だけの場合は未入力として扱い、既存の値は消える。 */
  @Size(max = ReleaseNote.UPGRADE_INSTRUCTIONS_MAX_LENGTH)
  private @Nullable String upgradeInstructions;
}
