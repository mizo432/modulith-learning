package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説更新コマンド（UC-DIS-011）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateHypothesisCommand {
  @NonNull private SnowflakeId hypothesisId;

  @NonNull private String title;

  @Nullable private String hypothesisContent;

  @NonNull private String verificationMethod;

  @Nullable private HypothesisStatus status;
}
