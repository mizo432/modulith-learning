package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.DeployResult;

/** デプロイ実行リクエスト（UC-AD-007 基本フロー3）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class ExecuteDeployRequest {

  /** 実行する従業員の ID（必須。計画が属するプロダクトの開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** デプロイ対象環境（必須、BUC-AD-03 制約1）。 */
  @NotBlank
  @Size(max = DeployResult.ENVIRONMENT_MAX_LENGTH)
  private @Nullable String environment;

  /** デプロイするバージョン（必須、BUC-AD-03 制約1）。 */
  @NotBlank
  @Size(max = DeployResult.DEPLOY_VERSION_MAX_LENGTH)
  private @Nullable String deployVersion;

  /** ロールバック手順（任意、INF-AD-03）。省略・空白だけの場合は未入力として扱う。 */
  @Size(max = DeployResult.ROLLBACK_PROCEDURE_MAX_LENGTH)
  private @Nullable String rollbackProcedure;
}
