package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.ScopeChangeType;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Scope Change 記録コマンド（UC-SP-024）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordSprintScopeChangeCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable SnowflakeId taskId;
  private @Nullable ScopeChangeType changeType;
  private @Nullable String reason;
  private @Nullable SnowflakeId actorEmployeeId;
}
