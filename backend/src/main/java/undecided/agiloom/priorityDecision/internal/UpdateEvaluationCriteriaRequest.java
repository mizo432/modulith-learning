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
 * 評価基準更新リクエスト（UC-PR-002 基本フロー3〜5）。ID は文字列で受け取る。
 *
 * <p>修正するのは評価項目と重みだけ（UC-PR-002 基本フロー3）のため、備考は受け取らない。本文に含まれていても無視する。評価項目
 * ごとの入力は {@link EvaluationCriterionItemRequest} で検証し、項目をまたぐ規則はドメインが検証する。
 */
@Data
@NoArgsConstructor
class UpdateEvaluationCriteriaRequest {

  /** 更新する従業員の ID（必須。プロダクトの PO であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 変更理由（必須、UC-PR-002 制約2）。 */
  @NotBlank
  @Size(max = EvaluationCriteria.CHANGE_REASON_MAX_LENGTH)
  private @Nullable String reason;

  /** 更新後の評価項目（必須、入力の順、UC-PR-002 代替フロー3a）。 */
  @NotEmpty private @Nullable List<@NotNull @Valid EvaluationCriterionItemRequest> items;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須項目を確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  UpdateEvaluationCriteriaCommand toCommand(SnowflakeId productId) {
    return new UpdateEvaluationCriteriaCommand(
        productId,
        Objects.requireNonNull(items).stream().map(EvaluationCriterionItemRequest::toInput).toList(),
        Objects.requireNonNull(reason),
        RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }
}
