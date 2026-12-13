package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;

/** リリース更新リクエスト（UC-AD-002 基本フロー4）。すべての項目を置き換える。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class UpdateReleaseRequest {

  /** 更新する従業員の ID（必須。計画が属するプロダクトの PO または開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** リリース名（必須、UC-AD-002 制約1 リリース対象、INF-AD-01）。 */
  @NotBlank
  @Size(max = ReleasePlan.NAME_MAX_LENGTH)
  private @Nullable String name;

  /** 対象バージョン（必須、UC-AD-002 制約1 リリース対象、INF-AD-01）。 */
  @NotBlank
  @Size(max = ReleasePlan.TARGET_VERSION_MAX_LENGTH)
  private @Nullable String targetVersion;

  /** 計画日付（必須、UC-AD-002 制約1 日付、INF-AD-01）。 */
  @NotNull private @Nullable LocalDate plannedDate;

  /** 依存関係（任意、INF-AD-01）。省略・空白だけの場合は未入力として扱い、既存の値は消える。 */
  @Size(max = ReleasePlan.DEPENDENCIES_MAX_LENGTH)
  private @Nullable String dependencies;
}
