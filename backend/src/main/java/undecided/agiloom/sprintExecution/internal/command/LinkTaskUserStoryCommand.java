package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** タスクと User Story の関連付けコマンド（UC-SP-023）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LinkTaskUserStoryCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable SnowflakeId taskId;
  /** 関連付ける User Story のID。 */
  private @Nullable SnowflakeId backlogItemId;
  private @Nullable SnowflakeId actorEmployeeId;
}
