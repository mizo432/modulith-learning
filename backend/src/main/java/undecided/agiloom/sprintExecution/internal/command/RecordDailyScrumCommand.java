package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** デイリースクラム記録コマンド（UC-SP-016）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordDailyScrumCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable String yesterdayWork;
  private @Nullable String todayWork;
  private @Nullable String blockers;
  /** Sprint Goal に向けた状況（必須）。 */
  private @Nullable String goalStatus;
  private @Nullable String planAdjustment;
  /** 記録する開発チームメンバーの従業員ID。 */
  private @Nullable SnowflakeId actorEmployeeId;
}
