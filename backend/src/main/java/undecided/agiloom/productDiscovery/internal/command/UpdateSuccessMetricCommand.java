package undecided.agiloom.productDiscovery.internal.command;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標更新コマンド（UC-DIS-021）。必須項目の null・空白はコマンドサービスで検証する。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSuccessMetricCommand {
  @NonNull private SnowflakeId successMetricId;

  @Nullable private String name;

  @Nullable private String definition;

  @Nullable private String unit;

  @Nullable private BigDecimal baseline;

  @Nullable private BigDecimal targetValue;

  @Nullable private String dataSource;

  @Nullable private String updateFrequency;
}
