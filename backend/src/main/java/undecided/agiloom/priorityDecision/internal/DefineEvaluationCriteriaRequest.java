package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準定義リクエスト（UC-PR-001 基本フロー3〜5）。ID は文字列で受け取る。
 *
 * <p>評価項目ごとの入力は {@link EvaluationCriterionItemRequest} で検証する。項目をまたぐ規則（必須カテゴリ・重みの合計・重複）は
 * ドメインが検証する。
 */
@Data
@NoArgsConstructor
class DefineEvaluationCriteriaRequest {

  /** 定義する従業員の ID（必須。プロダクトの PO であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 備考（任意、INF-PR-01）。 */
  @Size(max = EvaluationCriteria.REMARKS_MAX_LENGTH)
  private @Nullable String remarks;

  /** 評価項目（必須、入力の順、UC-PR-001 代替フロー3a）。 */
  @NotEmpty private @Nullable List<@NotNull @Valid EvaluationCriterionItemRequest> items;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須項目を確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  DefineEvaluationCriteriaCommand toCommand(SnowflakeId productId) {
    return new DefineEvaluationCriteriaCommand(
        productId,
        Objects.requireNonNull(items).stream().map(EvaluationCriterionItemRequest::toInput).toList(),
        remarks,
        RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }
}
