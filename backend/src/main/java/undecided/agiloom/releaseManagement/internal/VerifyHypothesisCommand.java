package undecided.agiloom.releaseManagement.internal;

import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証コマンド（UC-AD-013）。
 *
 * @param releasePlanId 対象のリリース計画の ID
 * @param hypothesisName 仮説名
 * @param hypothesisContent 仮説内容
 * @param expectedResult 期待結果
 * @param verificationResult 検証結果（任意。null または空白なら未入力）
 * @param actorEmployeeId 記録を操作した従業員の ID（PO または開発者であることを検証する）
 */
record VerifyHypothesisCommand(
    SnowflakeId releasePlanId,
    String hypothesisName,
    String hypothesisContent,
    String expectedResult,
    @Nullable String verificationResult,
    SnowflakeId actorEmployeeId) {}
