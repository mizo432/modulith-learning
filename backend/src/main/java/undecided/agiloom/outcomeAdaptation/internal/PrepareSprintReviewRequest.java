package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;

/** Sprint Review 準備リクエスト（UC-SR-002）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class PrepareSprintReviewRequest {

  /** 準備を操作する従業員の ID（必須。チームの PO・SM・開発者であることを検証する、SR-02 制約1）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 成果（任意）。 */
  private @Nullable String summary;

  /** デモ対象インクリメント（必須。デモ対象がない場合は空のリスト）。 */
  @NotNull private @Nullable List<@Valid @NotNull DemoTarget> demoTargets;

  /** 完了していない Sprint Backlog 項目とその理由（必須。ない場合は空のリスト）。 */
  @NotNull private @Nullable List<@Valid @NotNull IncompleteItem> incompleteItems;

  /** デモ対象がないことを確認済みか（代替フロー5a）。省略時は確認していないものとして扱う。 */
  private @Nullable Boolean proceedWithoutDemo;

  /** デモ対象インクリメント（INF-SR-04）。 */
  @Data
  @NoArgsConstructor
  static class DemoTarget {

    /** インクリメント名（必須）。 */
    @NotBlank
    @Size(max = SprintReviewDemoTarget.INCREMENT_NAME_MAX_LENGTH)
    private @Nullable String incrementName;

    /** 説明（任意）。 */
    private @Nullable String description;

    /** デモ対象の Sprint Backlog 項目の ID（必須）。 */
    @NotBlank private @Nullable String sprintBacklogItemId;
  }

  /** 完了していない Sprint Backlog 項目とその理由（代替フロー4a）。 */
  @Data
  @NoArgsConstructor
  static class IncompleteItem {

    /** Sprint Backlog 項目の ID（必須）。 */
    @NotBlank private @Nullable String sprintBacklogItemId;

    /** 未完了の理由（必須、制約2）。 */
    @NotBlank private @Nullable String reason;
  }
}
