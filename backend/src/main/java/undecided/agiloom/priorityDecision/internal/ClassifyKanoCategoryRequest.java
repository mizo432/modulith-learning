package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Objects;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano 分類リクエスト（UC-PR-005 基本フロー3〜4）。ID は文字列で受け取る。
 *
 * <p>Kano カテゴリはコード値（INF-PR-10、ADR-003）だけを受け付け、それ以外の値は本文を読めない入力（400）になる（制約1）。未選択
 * （省略・null）は 400 にする（代替フロー3a）。判断理由・備考は受け取らない（docs/plans/issue-1020-plan.md M2）。
 */
@Data
@NoArgsConstructor
class ClassifyKanoCategoryRequest {

  /** 分類する従業員の ID（必須。要求項目の所属チームの PO であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** Kano カテゴリ（必須、UC-PR-005 代替フロー3a・制約1）。 */
  @NotNull private @Nullable KanoCategory kanoCategory;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須であることを確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  ClassifyKanoCategoryCommand toCommand(SnowflakeId backlogItemId) {
    return new ClassifyKanoCategoryCommand(
        backlogItemId,
        Objects.requireNonNull(kanoCategory),
        RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }
}
