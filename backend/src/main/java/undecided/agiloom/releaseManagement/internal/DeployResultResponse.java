package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.agiloom.releaseManagement.spi.DeployResultStatus;

/**
 * デプロイ結果のレスポンス。デプロイ実行（UC-AD-007）の 201 の応答と、デプロイ結果の参照（UC-AD-008）の応答に使う。ID は
 * JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id デプロイ結果の ID
 * @param releasePlanId 関連付けたリリース計画の ID
 * @param environment デプロイ対象環境
 * @param deployVersion デプロイしたバージョン
 * @param rollbackProcedure ロールバック手順（未入力なら null）
 * @param status 状態（コード値）
 * @param startedAt デプロイ開始日時
 * @param finishedAt デプロイ終了日時（デプロイ中なら null）
 * @param errorMessage エラーメッセージ（なければ null）
 * @param executedBy 実行者（従業員の ID）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record DeployResultResponse(
    String id,
    String releasePlanId,
    String environment,
    String deployVersion,
    @Nullable String rollbackProcedure,
    DeployResultStatus status,
    LocalDateTime startedAt,
    @Nullable LocalDateTime finishedAt,
    @Nullable String errorMessage,
    String executedBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static DeployResultResponse from(DeployResult result) {
    return new DeployResultResponse(
        ResponseIds.of(result.getId()),
        ResponseIds.of(result.getReleasePlanId()),
        result.getEnvironment(),
        result.getDeployVersion(),
        result.getRollbackProcedure(),
        result.getStatus(),
        result.getStartedAt(),
        result.getFinishedAt(),
        result.getErrorMessage(),
        ResponseIds.of(result.getExecutedBy()),
        result.getCreatedAt(),
        result.getUpdatedAt());
  }
}
