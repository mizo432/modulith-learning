package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標登録リクエスト（UC-DIS-020）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterSuccessMetricRequest {
  @NotNull private SnowflakeId productGoalId;

  @NotBlank
  @Size(max = SuccessMetric.NAME_MAX_LENGTH)
  private String name;

  @NotBlank private String definition;

  @Size(max = SuccessMetric.UNIT_MAX_LENGTH)
  private String unit;

  @Digits(
      integer = SuccessMetric.METRIC_VALUE_INTEGER_DIGITS,
      fraction = SuccessMetric.METRIC_VALUE_SCALE)
  private BigDecimal baseline;

  @Digits(
      integer = SuccessMetric.METRIC_VALUE_INTEGER_DIGITS,
      fraction = SuccessMetric.METRIC_VALUE_SCALE)
  private BigDecimal targetValue;

  @Size(max = SuccessMetric.DATA_SOURCE_MAX_LENGTH)
  private String dataSource;

  // 空文字は未入力として扱うため、形式の検証はコマンドサービスで行う（Stakeholder と同じ）
  @Size(max = SuccessMetric.CATEGORY_CODE_MAX_LENGTH)
  private String updateFrequency;
}
