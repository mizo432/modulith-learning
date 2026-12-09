package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 障害登録コマンド（UC-SP-009）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterImpedimentCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable String title;
  /** 阻害要因。 */
  private @Nullable String description;
  private @Nullable String impact;
  private @Nullable SnowflakeId assigneeId;
  private @Nullable SnowflakeId actorEmployeeId;
}
