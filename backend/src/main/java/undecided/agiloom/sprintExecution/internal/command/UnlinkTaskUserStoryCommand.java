package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** タスクと User Story の関連解除コマンド（UC-SP-023）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UnlinkTaskUserStoryCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable SnowflakeId taskId;
  private @Nullable SnowflakeId actorEmployeeId;
}
