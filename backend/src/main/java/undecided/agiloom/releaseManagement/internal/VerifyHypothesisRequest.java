package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;

/** 仮説検証リクエスト（UC-AD-013 基本フロー3）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class VerifyHypothesisRequest {

  /** 記録する従業員の ID（必須。計画が属するプロダクトの PO または開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 仮説名（必須、INF-AD-06）。 */
  @NotBlank
  @Size(max = HypothesisVerification.HYPOTHESIS_NAME_MAX_LENGTH)
  private @Nullable String hypothesisName;

  /** 仮説（仮説内容。必須、1000 文字以内、UC-AD-013 制約1・制約2）。 */
  @NotBlank
  @Size(max = HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH)
  private @Nullable String hypothesisContent;

  /** 期待結果（必須、UC-AD-013 制約1）。 */
  @NotBlank
  @Size(max = HypothesisVerification.EXPECTED_RESULT_MAX_LENGTH)
  private @Nullable String expectedResult;

  /** 検証結果（任意、INF-AD-06）。入力されていれば検証完了として記録する。 */
  @Size(max = HypothesisVerification.VERIFICATION_RESULT_MAX_LENGTH)
  private @Nullable String verificationResult;
}
