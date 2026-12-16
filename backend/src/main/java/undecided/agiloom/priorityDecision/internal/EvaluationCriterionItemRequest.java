package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Objects;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;

/**
 * 評価項目のリクエスト（UC-PR-001 基本フロー3・4、UC-PR-002 基本フロー3）。評価基準の定義と更新のリクエストで使う。
 *
 * <p>評価項目ごとの入力（必須、最大文字数、重みの範囲と桁数）をここで検証する。重みは小数を丸めずに受け付けるよう
 * {@link BigDecimal} で受け取る。カテゴリはコード値（VAR-PR-02、ADR-003）だけを受け付け、それ以外の値は本文を読めない入力（400）
 * になる。
 */
@Data
@NoArgsConstructor
class EvaluationCriterionItemRequest {

  /** 評価カテゴリ（必須、BR-PR-01）。 */
  @NotNull private @Nullable EvaluationCategory category;

  /** 項目名（必須、BR-PR-01）。 */
  @NotBlank
  @Size(max = EvaluationCriteria.ITEM_NAME_MAX_LENGTH)
  private @Nullable String name;

  /** 重み（必須、基本フロー4）。 */
  @NotNull
  @DecimalMin(EvaluationCriteria.WEIGHT_MIN)
  @DecimalMax(EvaluationCriteria.WEIGHT_MAX)
  @Digits(
      integer = EvaluationCriteria.WEIGHT_INTEGER_DIGITS,
      fraction = EvaluationCriteria.WEIGHT_FRACTION_DIGITS)
  private @Nullable BigDecimal weight;

  /** 評価項目の入力に変換する。Bean Validation で必須項目を確かめた後に呼ぶ。 */
  EvaluationCriterionItemInput toInput() {
    return new EvaluationCriterionItemInput(
        Objects.requireNonNull(category), Objects.requireNonNull(name), Objects.requireNonNull(weight));
  }
}
