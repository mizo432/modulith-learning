package undecided.agiloom.productDiscovery.internal.command;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goal作成コマンド（UC-DIS-004）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateProductGoalCommand {
  @Nullable private SnowflakeId productVisionId;

  @NonNull private String title;

  @NonNull private String description;

  @Nullable private LocalDate startDate;

  @Nullable private LocalDate endDate;
}
