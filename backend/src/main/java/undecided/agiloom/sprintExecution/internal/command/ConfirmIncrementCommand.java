package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** インクリメント完成確認コマンド（UC-SP-015）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmIncrementCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable SnowflakeId sprintBacklogItemId;
  private @Nullable Boolean definitionOfDoneSatisfied;
  private @Nullable String confirmationNotes;
  private @Nullable SnowflakeId actorEmployeeId;
}
