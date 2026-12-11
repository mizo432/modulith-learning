package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Urgentタスク登録コマンド（UC-SP-020）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterUrgentTaskCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable String title;
  private @Nullable String description;
  private @Nullable SnowflakeId actorEmployeeId;
}
