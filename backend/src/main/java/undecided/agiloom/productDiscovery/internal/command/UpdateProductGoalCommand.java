package undecided.agiloom.productDiscovery.internal.command;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goal更新コマンド（UC-DIS-005）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProductGoalCommand {
  @NonNull private SnowflakeId productGoalId;

  @NonNull private String title;

  @NonNull private String description;

  @Nullable private LocalDate startDate;

  @Nullable private LocalDate endDate;

  @Nullable private ProductGoalStatus status;
}
