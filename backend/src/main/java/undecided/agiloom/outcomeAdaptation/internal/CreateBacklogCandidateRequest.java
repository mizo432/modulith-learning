package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;

/** バックログ候補作成リクエスト（UC-SR-010）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class CreateBacklogCandidateRequest {

  /** 作成する従業員の ID（必須。チームの PO であることを検証する、制約3）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 種類のコード値（必須。定義にない値・表示ラベルは 400、INF-SR-07 #3・ADR-003）。 */
  @NotBlank private @Nullable String type;

  /** タイトル（必須、INF-SR-07 #4）。 */
  @NotBlank
  @Size(max = BacklogCandidate.TITLE_MAX_LENGTH)
  private @Nullable String title;

  /** 説明（任意、INF-SR-07 #5）。 */
  private @Nullable String description;

  /** 優先順位（必須、UC-SR-010 基本フロー7・制約2）。 */
  @NotNull
  @Min(BacklogCandidate.PRIORITY_MIN)
  private @Nullable Integer priority;
}
