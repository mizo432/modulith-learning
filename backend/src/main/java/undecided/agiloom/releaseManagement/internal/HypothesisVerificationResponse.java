package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.agiloom.releaseManagement.spi.HypothesisVerificationStatus;

/**
 * 仮説検証（INF-AD-06）の API の応答。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id 仮説検証の ID
 * @param releasePlanId 関連付けたリリース計画の ID
 * @param hypothesisName 仮説名
 * @param hypothesisContent 仮説内容
 * @param expectedResult 期待結果
 * @param verificationResult 検証結果（未入力なら null）
 * @param status 状態（コード値）
 * @param createdBy 作成者（従業員の ID）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record HypothesisVerificationResponse(
    String id,
    String releasePlanId,
    String hypothesisName,
    String hypothesisContent,
    String expectedResult,
    @Nullable String verificationResult,
    HypothesisVerificationStatus status,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static HypothesisVerificationResponse from(HypothesisVerification verification) {
    return new HypothesisVerificationResponse(
        ResponseIds.of(verification.getId()),
        ResponseIds.of(verification.getReleasePlanId()),
        verification.getHypothesisName(),
        verification.getHypothesisContent(),
        verification.getExpectedResult(),
        verification.getVerificationResult(),
        verification.getStatus(),
        ResponseIds.of(verification.getCreatedBy()),
        verification.getCreatedAt(),
        verification.getUpdatedAt());
  }
}
