package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;

/** Reviewの決定事項記録リクエスト（UC-SR-012）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class RecordReviewDecisionRequest {

  /** 記録する従業員の ID（必須。チームの PO・SM であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 決定事項（必須、基本フロー2）。 */
  @NotBlank private @Nullable String decision;

  /** 決定理由（必須、基本フロー3・制約1）。 */
  @NotBlank private @Nullable String reason;

  /** Review 中の議論内容（任意）。 */
  private @Nullable String discussion;

  /** 継続確認事項（任意。省略は継続確認事項なし、代替フロー4a）。並び順のまま保存する。 */
  private @Nullable List<@Valid @NotNull Action> actions;

  /** 継続確認事項。 */
  @Data
  @NoArgsConstructor
  static class Action {

    /** 確認事項（必須、基本フロー4）。 */
    @NotBlank private @Nullable String content;

    /** 担当者の名前（任意、基本フロー5）。 */
    @Size(max = ReviewAction.ASSIGNEE_MAX_LENGTH)
    private @Nullable String assignee;

    /** 期限（任意、基本フロー5。ISO 8601 の日付。形式が不正なら 400）。 */
    private @Nullable LocalDate dueDate;
  }
}
