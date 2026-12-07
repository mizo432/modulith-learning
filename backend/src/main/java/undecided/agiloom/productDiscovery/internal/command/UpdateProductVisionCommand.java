package undecided.agiloom.productDiscovery.internal.command;

import lombok.Builder;
import lombok.Data;
import lombok.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Vision更新コマンド（UC-DIS-002）。 */
@Data
@Builder
public class UpdateProductVisionCommand {

  @NonNull private SnowflakeId productVisionId;
  @NonNull private String targetUsers;
  @NonNull private String problem;
  @NonNull private String futureVision;
}
