package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;

/** 成功指標更新リクエスト（UC-DIS-021）。検証ルールは登録時と同じ。コード形式の検証はコマンドサービスで行う。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSuccessMetricRequest {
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

  @Size(max = SuccessMetric.CATEGORY_CODE_MAX_LENGTH)
  private String updateFrequency;
}
