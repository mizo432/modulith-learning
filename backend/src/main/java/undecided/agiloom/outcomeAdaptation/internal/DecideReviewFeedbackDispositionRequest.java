package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;

/** フィードバック対応方針決定リクエスト（UC-SR-009）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class DecideReviewFeedbackDispositionRequest {

  /** 決定する従業員の ID（必須。チームの PO であることを検証する、制約3）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 対応方針のコード値（必須。定義にない値・表示ラベルは 400、INF-SR-13・ADR-003）。 */
  @NotBlank private @Nullable String disposition;

  /** 判断理由（すべての方針で必須、基本フロー7・制約2・代替フロー6a）。 */
  @NotBlank private @Nullable String reason;

  /** 確認対象者（NEED_INFO のときだけ必須、代替フロー6b）。 */
  @Size(max = ReviewFeedbackDisposition.CONFIRMATION_TARGET_MAX_LENGTH)
  private @Nullable String confirmationTarget;

  /** 確認事項（NEED_INFO のときだけ必須、代替フロー6b）。 */
  private @Nullable String confirmationItems;
}
