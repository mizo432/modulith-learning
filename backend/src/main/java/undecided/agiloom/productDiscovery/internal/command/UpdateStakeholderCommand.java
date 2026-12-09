package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** ステークホルダー更新コマンド（UC-DIS-015）。必須項目の null・空白はコマンドサービスで検証する。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateStakeholderCommand {
  @NonNull private SnowflakeId stakeholderId;

  @Nullable private String name;

  @Nullable private String organization;

  @Nullable private String interest;

  @Nullable private String impactScope;

  @Nullable private String contactMethod;
}
