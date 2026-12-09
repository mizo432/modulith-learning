package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Goal設定コマンド（UC-SP-004）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SetSprintGoalCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable String goalDescription;
  private @Nullable String relatedItems;
}
