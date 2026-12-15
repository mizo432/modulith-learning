package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-009「仮説が検証された」（UC-AD-013 後置条件）。
 *
 * <p>EVT 属性一覧の仮説名・仮説内容・期待結果・検証結果・状態・作成者・作成日時を持つ。関連付けたリリース計画を受信側が特定できるよう、
 * リリース計画の ID も持つ。作成者は従業員の ID で持つ（docs/plans/issue-786-plan.md H8）。
 *
 * @param hypothesisVerificationId 登録した仮説検証の ID
 * @param releasePlanId 関連付けたリリース計画の ID
 * @param hypothesisName 仮説名
 * @param hypothesisContent 仮説内容
 * @param expectedResult 期待結果
 * @param verificationResult 検証結果（未入力なら null）
 * @param status 状態（検証結果がなければ検証中、あれば検証完了）
 * @param createdBy 記録した従業員の ID（PO または開発者）
 * @param createdAt 作成日時
 */
public record HypothesisVerified(
    SnowflakeId hypothesisVerificationId,
    SnowflakeId releasePlanId,
    String hypothesisName,
    String hypothesisContent,
    String expectedResult,
    @Nullable String verificationResult,
    HypothesisVerificationStatus status,
    SnowflakeId createdBy,
    LocalDateTime createdAt) {}
