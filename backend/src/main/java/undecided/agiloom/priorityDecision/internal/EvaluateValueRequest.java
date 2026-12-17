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
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 価値評価リクエスト（UC-PR-004 基本フロー3〜4）。ID は文字列で受け取る。
 *
 * <p>価値スコアは整数（INF-PR-02 Integer）のため、小数を整数に丸めずに 400 にできるよう 10 進数で受け取り、整数部 2 桁・小数部 0 桁と
 * 範囲を検証してから整数に変換する（docs/plans/issue-1019-plan.md D1）。判断理由は受け取らない（M2）。
 */
@Data
@NoArgsConstructor
class EvaluateValueRequest {

  /** 価値スコアの整数部の最大桁数（{@link PriorityScore#VALUE_SCORE_MAX} の桁数）。 */
  private static final int VALUE_SCORE_INTEGER_DIGITS = 2;

  /** 評価する従業員の ID（必須。要求項目の所属チームの PO であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 価値スコア（必須、整数、UC-PR-004 制約1）。 */
  @NotNull
  @Min(PriorityScore.VALUE_SCORE_MIN)
  @Max(PriorityScore.VALUE_SCORE_MAX)
  @Digits(integer = VALUE_SCORE_INTEGER_DIGITS, fraction = 0)
  private @Nullable BigDecimal valueScore;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須・範囲・整数であることを確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  EvaluateValueCommand toCommand(SnowflakeId backlogItemId) {
    return new EvaluateValueCommand(
        backlogItemId,
        Objects.requireNonNull(valueScore).intValueExact(),
        RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }
}
