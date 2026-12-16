package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準定義リクエスト（UC-PR-001 基本フロー3〜5）。ID は文字列で受け取る。
 *
 * <p>評価項目ごとの入力（必須、最大文字数、重みの範囲と桁数）をここで検証する。重みは小数を丸めずに受け付けるよう
 * {@link BigDecimal} で受け取る。カテゴリはコード値（VAR-PR-02、ADR-003）だけを受け付け、それ以外の値は本文を読めない入力（400）
 * になる。項目をまたぐ規則（必須カテゴリ・重みの合計・重複）はドメインが検証する。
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
  @NotEmpty private @Nullable List<@NotNull @Valid Item> items;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須項目を確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  DefineEvaluationCriteriaCommand toCommand(SnowflakeId productId) {
    return new DefineEvaluationCriteriaCommand(
        productId,
        Objects.requireNonNull(items).stream().map(Item::toCommandItem).toList(),
        remarks,
        RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }

  /** 評価項目の入力（UC-PR-001 基本フロー3・4）。 */
  @Data
  @NoArgsConstructor
  static class Item {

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

    DefineEvaluationCriteriaCommand.Item toCommandItem() {
      return new DefineEvaluationCriteriaCommand.Item(
          Objects.requireNonNull(category),
          Objects.requireNonNull(name),
          Objects.requireNonNull(weight));
    }
  }
}
