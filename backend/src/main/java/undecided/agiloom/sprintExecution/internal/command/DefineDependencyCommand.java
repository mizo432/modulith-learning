package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.supporting.snowflake.SnowflakeId;

/** 依存関係定義コマンド（UC-SP-012）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DefineDependencyCommand {
  private @Nullable SnowflakeId sprintId;
  /** 依存元（依存関係を定義する対象として選択した）Sprint Backlog項目のID。 */
  private @Nullable SnowflakeId sourceItemId;
  /** 依存先の Sprint Backlog項目のID。 */
  private @Nullable SnowflakeId targetItemId;
  private @Nullable DependencyType dependencyType;
  private @Nullable String description;
  private @Nullable SnowflakeId actorEmployeeId;
}
