package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Objects;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * コスト見積りリクエスト（UC-PR-007 基本フロー3〜4）。ID は文字列で受け取る。
 *
 * <p>実装コスト・維持コストは整数（INF-PR-05 Integer）のため、小数を整数に丸めずに 400 にできるよう 10 進数で受け取り、範囲と小数部
 * 0 桁を検証してから整数に変換する（docs/plans/issue-1022-plan.md M4、EvaluateValueRequest と同じ方式）。実装コストは必須
 * （代替フロー3a）、維持コストは任意で、値があるときだけ検証する（M3）。単位はコード値（ADR-003）だけを受け付け、それ以外の値は
 * 本文を読めない入力（400）になる（制約1、M5）。備考は受け取らない（M7）。
 */
@Data
@NoArgsConstructor
class EstimateCostRequest {

  /** 見積もる従業員の ID（必須。要求項目の所属チームの開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 実装コスト（必須、1 以上の整数、UC-PR-007 代替フロー3a）。 */
  @NotNull
  @Min(CostEstimate.COST_MIN)
  @Max(CostEstimate.COST_MAX)
  @Digits(integer = CostEstimate.COST_INTEGER_DIGITS, fraction = 0)
  private @Nullable BigDecimal implementationCost;

  /** 維持コスト（任意、1 以上の整数）。 */
  @Min(CostEstimate.COST_MIN)
  @Max(CostEstimate.COST_MAX)
  @Digits(integer = CostEstimate.COST_INTEGER_DIGITS, fraction = 0)
  private @Nullable BigDecimal maintenanceCost;

  /** コストの単位（必須、UC-PR-007 制約1）。 */
  @NotNull private @Nullable CostUnit costUnit;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須・範囲・整数であることを確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  EstimateCostCommand toCommand(SnowflakeId backlogItemId) {
    return new EstimateCostCommand(
        backlogItemId,
        Objects.requireNonNull(implementationCost).intValueExact(),
        maintenanceCost == null ? null : maintenanceCost.intValueExact(),
        Objects.requireNonNull(costUnit),
        RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }
}
