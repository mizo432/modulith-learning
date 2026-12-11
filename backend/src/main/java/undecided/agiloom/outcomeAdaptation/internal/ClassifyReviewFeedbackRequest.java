package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** フィードバック分類リクエスト（UC-SR-008）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class ClassifyReviewFeedbackRequest {

  /** 分類する従業員の ID（必須。チームの PO であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 分類するフィードバックの ID（必須・1 件以上。複数指定は一括分類、代替フロー2a）。 */
  @NotEmpty private @Nullable List<@NotBlank String> feedbackIds;

  /** 分類のコード値（必須。定義にない値・表示ラベルは 400、制約1・ADR-003）。 */
  @NotBlank private @Nullable String category;
}
