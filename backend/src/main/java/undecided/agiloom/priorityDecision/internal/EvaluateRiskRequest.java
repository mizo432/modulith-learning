package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Objects;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リスク評価リクエスト（UC-PR-006 基本フロー3〜5）。ID は文字列で受け取る。
 *
 * <p>リスクレベルはコード値（INF-PR-11、ADR-003）だけを受け付け、それ以外の値は本文を読めない入力（400）になる（制約1）。未設定
 * （省略・null）は 400 にする（代替フロー4a）。発生確率と影響度は任意で、値があるときだけ範囲と桁数を検証する
 * （docs/plans/issue-1021-plan.md M3・M4）。丸めずに受け付けるよう {@link BigDecimal} で受け取る。リスク内容・備考・判断理由は
 * 受け取らない（M2）。
 */
@Data
@NoArgsConstructor
class EvaluateRiskRequest {

  /** 評価する従業員の ID（必須。要求項目の所属チームの PO または開発者であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** リスクレベル（必須、UC-PR-006 代替フロー4a・制約1）。 */
  @NotNull private @Nullable RiskLevel riskLevel;

  /** 発生確率（任意、INF-PR-04 0〜1）。 */
  @DecimalMin(RiskAssessment.PROBABILITY_MIN)
  @DecimalMax(RiskAssessment.PROBABILITY_MAX)
  @Digits(
      integer = RiskAssessment.PROBABILITY_INTEGER_DIGITS,
      fraction = RiskAssessment.FRACTION_DIGITS)
  private @Nullable BigDecimal probability;

  /** 影響度（任意、INF-PR-04 1〜10）。 */
  @DecimalMin(RiskAssessment.IMPACT_MIN)
  @DecimalMax(RiskAssessment.IMPACT_MAX)
  @Digits(integer = RiskAssessment.IMPACT_INTEGER_DIGITS, fraction = RiskAssessment.FRACTION_DIGITS)
  private @Nullable BigDecimal impact;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須であることを確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  EvaluateRiskCommand toCommand(SnowflakeId backlogItemId) {
    return new EvaluateRiskCommand(
        backlogItemId,
        Objects.requireNonNull(riskLevel),
        probability,
        impact,
        RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }
}
