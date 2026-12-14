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
 * 成功指標定義リクエスト（UC-AD-010 基本フロー3）。ID は文字列で受け取る。
 *
 * <p>目標値は小数を整数へ暗黙に丸めて受け付けないよう {@link BigDecimal} で受け取り、正の整数であること（UC-AD-010 制約2）と
 * 桁数の上限をここで検証する。
 */
@Data
@NoArgsConstructor
class DefineReleaseSuccessMetricRequest {

  /** 定義する従業員の ID（必須。計画が属するプロダクトの PO であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /** 指標名（必須、INF-AD-05）。 */
  @NotBlank
  @Size(max = ReleaseSuccessMetric.NAME_MAX_LENGTH)
  private @Nullable String name;

  /** 目標値（必須、正の整数、UC-AD-010 制約1・制約2）。 */
  @NotNull
  @Positive
  @Digits(integer = ReleaseSuccessMetric.TARGET_VALUE_MAX_DIGITS, fraction = 0)
  private @Nullable BigDecimal targetValue;

  /** 測定方法（必須、UC-AD-010 制約1）。 */
  @NotBlank
  @Size(max = ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH)
  private @Nullable String measurementMethod;

  /** 測定頻度（必須、BUC-AD-05 制約1。カテゴリーのコード値、ADR-004）。 */
  @NotBlank
  @Size(max = ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH)
  @Pattern(regexp = ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_PATTERN)
  private @Nullable String measurementFrequency;

  /** 単位（必須、INF-AD-05）。 */
  @NotBlank
  @Size(max = ReleaseSuccessMetric.UNIT_MAX_LENGTH)
  private @Nullable String unit;
}
