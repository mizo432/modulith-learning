package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験計画作成コマンド（UC-DIS-025）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateExperimentPlanCommand {
  @NonNull private SnowflakeId hypothesisId;

  @NonNull private String title;

  @NonNull private String planContent;
}
