package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験結果記録コマンド（UC-DIS-026）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordExperimentResultCommand {
  @NonNull private SnowflakeId experimentPlanId;

  @NonNull private String result;

  @Nullable private String learning;
}
