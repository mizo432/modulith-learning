package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** インクリメントデモリクエスト（UC-SR-006）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class DemonstrateIncrementRequest {

  /** デモを記録する従業員の ID（必須。チームの開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 説明（任意。省略した場合は準備時の説明を残す）。 */
  private @Nullable String description;

  /** デモの成否のコード値（必須。定義にない値・表示ラベルは 400、ADR-003）。 */
  @NotBlank private @Nullable String outcome;

  /** 実施結果（任意）。 */
  private @Nullable String result;

  /** 失敗の理由（成否が失敗のときは必須、成功のときは指定できない）。 */
  private @Nullable String failureReason;
}
