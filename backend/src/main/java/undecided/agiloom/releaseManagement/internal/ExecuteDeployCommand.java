package undecided.agiloom.releaseManagement.internal;

import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デプロイ実行コマンド（UC-AD-007）。
 *
 * @param releasePlanId デプロイ結果を関連付けるリリース計画の ID
 * @param environment デプロイ対象環境
 * @param deployVersion デプロイするバージョン
 * @param rollbackProcedure ロールバック手順（任意）
 * @param actorEmployeeId デプロイを実行する従業員の ID（開発者であることを検証する）
 */
record ExecuteDeployCommand(
    SnowflakeId releasePlanId,
    String environment,
    String deployVersion,
    @Nullable String rollbackProcedure,
    SnowflakeId actorEmployeeId) {}
