package undecided.agiloom.sprintExecution.internal.command;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Urgentタスク更新コマンド（UC-SP-021）。全項目更新のため、担当者・優先順位を省略すると担当者なし・優先順位なしにする。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUrgentTaskCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable SnowflakeId taskId;
  /** 進捗（状態）。 */
  private @Nullable TaskStatus status;
  /** 担当者（従業員）のID。 */
  private @Nullable List<SnowflakeId> assigneeIds;
  /** 優先順位。数値が小さいほど優先度が高い。 */
  private @Nullable Integer priority;
  private @Nullable SnowflakeId actorEmployeeId;
}
