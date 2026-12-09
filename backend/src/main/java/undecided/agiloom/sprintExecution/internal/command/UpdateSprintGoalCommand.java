package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Goal更新コマンド（UC-SP-005）。全項目更新のため、関連項目が null なら消去する。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSprintGoalCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable String goalDescription;
  private @Nullable String relatedItems;
}
