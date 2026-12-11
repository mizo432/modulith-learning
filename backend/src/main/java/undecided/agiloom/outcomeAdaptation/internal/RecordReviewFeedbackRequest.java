package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;

/** ステークホルダーフィードバック記録リクエスト（UC-SR-007）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class RecordReviewFeedbackRequest {

  /** 記録する従業員の ID（必須。チームの PO・SM、またはステークホルダーの参加者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 内容（必須）。 */
  @NotBlank private @Nullable String content;

  /** 発言者（必須、制約3）。 */
  @NotBlank
  @Size(max = ReviewFeedback.SPEAKER_MAX_LENGTH)
  private @Nullable String speaker;

  /** 補足（任意）。 */
  private @Nullable String supplement;

  /** 関連する Story・Feature・Epic（任意。省略は関連なし、代替フロー4a）。並び順のまま保存する。 */
  private @Nullable List<@Valid @NotNull RelatedItem> relatedItems;

  /** 添付資料の参照（URL またはパス、任意。省略は添付なし、代替フロー5a）。並び順のまま保存する。 */
  private @Nullable List<@NotBlank String> attachments;

  /** 関連する Story・Feature・Epic。 */
  @Data
  @NoArgsConstructor
  static class RelatedItem {

    /** 種別のコード値（必須。定義にない値は 400、ADR-003）。 */
    @NotBlank private @Nullable String type;

    /** 関連先の ID（必須。数値でなければ 400）。 */
    @NotBlank private @Nullable String itemId;
  }
}
