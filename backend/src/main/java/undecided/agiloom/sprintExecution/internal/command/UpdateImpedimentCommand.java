package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 障害更新コマンド（UC-SP-010）。全項目更新のため、担当を省略すると未割り当てにする。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateImpedimentCommand {
  private @Nullable SnowflakeId sprintId;
  private @Nullable SnowflakeId impedimentId;
  /** 解消状況。 */
  private @Nullable ImpedimentStatus status;
  private @Nullable SnowflakeId assigneeId;
  private @Nullable SnowflakeId actorEmployeeId;
}
