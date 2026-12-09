package undecided.agiloom.productDiscovery.internal.command;

import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkMaxLength;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkRequiredText;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.normalizeOptionalText;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;

/** 成功指標の入力の検証と整形（項目辞書 2.3、UC-DIS-020 の制約 1・2）。 */
final class SuccessMetricInputs {

  private SuccessMetricInputs() {}

  /**
   * 指標名の必須・最大長を検証して返します。
   *
   * @throws IllegalArgumentException 未入力・空白のみ、または最大文字数を超える場合
   */
  static String checkName(@Nullable String name) {
    return checkRequiredText(name, SuccessMetric.NAME_MAX_LENGTH, "SuccessMetric name");
  }

  /**
   * 定義の必須を検証して返します（UC-DIS-020 の制約 1。最大長は項目辞書に無く TEXT とする）。
   *
   * @throws IllegalArgumentException 未入力・空白のみの場合
   */
  static String checkDefinition(@Nullable String definition) {
    String value = blankToNull(definition);
    if (value == null) {
      throw new IllegalArgumentException("SuccessMetric definition must not be blank");
    }
    return value;
  }

  /**
   * 単位の最大長を検証して返します。空白のみは null に正規化します。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  static @Nullable String normalizeUnit(@Nullable String unit) {
    return normalizeOptionalText(unit, SuccessMetric.UNIT_MAX_LENGTH, "SuccessMetric unit");
  }

  /**
   * データ元の最大長を検証して返します。空白のみは null に正規化します。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  static @Nullable String normalizeDataSource(@Nullable String dataSource) {
    return normalizeOptionalText(
        dataSource, SuccessMetric.DATA_SOURCE_MAX_LENGTH, "SuccessMetric dataSource");
  }

  /**
   * 更新頻度（カテゴリーコード）の最大長・形式を検証して返します。空白のみは null に正規化します。値集合の存在チェックは行いません。
   *
   * @throws IllegalArgumentException 最大文字数超過、またはコード形式でない場合
   */
  static @Nullable String normalizeUpdateFrequency(@Nullable String updateFrequency) {
    String value = blankToNull(updateFrequency);
    if (value != null) {
      checkMaxLength(value, SuccessMetric.CATEGORY_CODE_MAX_LENGTH, "SuccessMetric updateFrequency");
      if (!SuccessMetric.CATEGORY_CODE_PATTERN.matcher(value).matches()) {
        throw new IllegalArgumentException(
            "SuccessMetric updateFrequency must consist of uppercase letters and underscores");
      }
    }
    return value;
  }

  /**
   * 基準値・目標値が NUMERIC(20,4)（整数部 16 桁・小数部 4 桁）に収まることを検証して返します。小数部末尾の 0 は桁数に数えません。
   *
   * @throws IllegalArgumentException 整数部または小数部の桁数を超える場合
   */
  static @Nullable BigDecimal checkMetricValue(@Nullable BigDecimal value, String fieldName) {
    if (value == null) {
      return null;
    }
    BigDecimal stripped = value.stripTrailingZeros();
    int fractionDigits = Math.max(stripped.scale(), 0);
    int integerDigits = stripped.precision() - stripped.scale();
    if (fractionDigits > SuccessMetric.METRIC_VALUE_SCALE) {
      throw new IllegalArgumentException(
          fieldName
              + " must have at most "
              + SuccessMetric.METRIC_VALUE_SCALE
              + " fraction digits");
    }
    if (integerDigits > SuccessMetric.METRIC_VALUE_INTEGER_DIGITS) {
      throw new IllegalArgumentException(
          fieldName
              + " must have at most "
              + SuccessMetric.METRIC_VALUE_INTEGER_DIGITS
              + " integer digits");
    }
    return value;
  }
}
