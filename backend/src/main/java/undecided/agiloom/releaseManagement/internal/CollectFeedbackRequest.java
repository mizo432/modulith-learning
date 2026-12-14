package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.Feedback;

/** フィードバック収集リクエスト（UC-AD-015 基本フロー3）。 */
@Data
@NoArgsConstructor
class CollectFeedbackRequest {

  /** 利用者名（必須、INF-AD-07、docs/plans/issue-788-plan.md F2）。 */
  @NotBlank
  @Size(max = Feedback.USER_NAME_MAX_LENGTH)
  private @Nullable String userName;

  /** フィードバック内容（必須、2000 文字以内、UC-AD-015 制約1・制約2）。 */
  @NotBlank
  @Size(max = Feedback.CONTENT_MAX_LENGTH)
  private @Nullable String content;

  /** 分類（任意。カテゴリーのコード値、ADR-004、F5）。空白だけなら未入力として扱う。 */
  @Size(max = Feedback.CATEGORY_MAX_LENGTH)
  @Pattern(regexp = Feedback.OPTIONAL_CODE_PATTERN)
  private @Nullable String category;

  /** 重要度（任意。UC の「評価」、F3。カテゴリーのコード値、F5）。空白だけなら未入力として扱う。 */
  @Size(max = Feedback.IMPORTANCE_MAX_LENGTH)
  @Pattern(regexp = Feedback.OPTIONAL_CODE_PATTERN)
  private @Nullable String importance;
}
