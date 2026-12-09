package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** ボード更新（Sprint Backlog項目の状態移動）コマンド（UC-SP-008）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MoveSprintBacklogItemCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable SnowflakeId sprintBacklogItemId;
  private @Nullable TaskStatus targetStatus;
  private @Nullable SnowflakeId actorEmployeeId;
}
