package undecided.agiloom.productDiscovery.internal.presentation;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標レスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SuccessMetricResponse {
  private SnowflakeId id;
  private SnowflakeId productGoalId;
  private String name;
  private String definition;
  @Nullable private String unit;
  @Nullable private BigDecimal baseline;
  @Nullable private BigDecimal targetValue;
  @Nullable private String dataSource;
  @Nullable private String updateFrequency;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
