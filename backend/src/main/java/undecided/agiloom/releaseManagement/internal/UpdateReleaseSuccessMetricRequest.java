package undecided.agiloom.releaseManagement.internal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;

/**
 * 成功指標更新リクエスト（UC-AD-011 基本フロー4）。ID は文字列で受け取る。
 *
 * <p>修正できるのは目標値・測定方法・測定頻度だけで、指標名・単位は受け取らない（docs/plans/issue-784-plan.md U4）。目標値は小数を
 * 整数へ暗黙に丸めて受け付けないよう {@link BigDecimal} で受け取り、正の整数であること（UC-AD-011 制約2）と桁数の上限をここで
 * 検証する。制約は定義（UC-AD-010）と同じく ReleaseSuccessMetric の定数を参照する（ADR-002）。
 */
@Data
@NoArgsConstructor
class UpdateReleaseSuccessMetricRequest {

  /** 更新する従業員の ID（必須。計画が属するプロダクトの PO であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 目標値（必須、正の整数、UC-AD-011 制約1・制約2）。 */
  @NotNull
  @Positive
  @Digits(integer = ReleaseSuccessMetric.TARGET_VALUE_MAX_DIGITS, fraction = 0)
  private @Nullable BigDecimal targetValue;

  /** 測定方法（必須、UC-AD-011 制約1）。 */
  @NotBlank
  @Size(max = ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH)
  private @Nullable String measurementMethod;

  /** 測定頻度（必須、BUC-AD-05 制約1。カテゴリーのコード値、ADR-004）。 */
  @NotBlank
  @Size(max = ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH)
  @Pattern(regexp = ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_PATTERN)
  private @Nullable String measurementFrequency;
}
