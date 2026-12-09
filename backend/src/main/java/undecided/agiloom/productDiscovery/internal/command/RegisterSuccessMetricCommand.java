package undecided.agiloom.productDiscovery.internal.command;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標登録コマンド（UC-DIS-020）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterSuccessMetricCommand {
  @NonNull private SnowflakeId productGoalId;

  @NonNull private String name;

  @NonNull private String definition;

  @Nullable private String unit;

  @Nullable private BigDecimal baseline;

  @Nullable private BigDecimal targetValue;

  @Nullable private String dataSource;

  @Nullable private String updateFrequency;
}
