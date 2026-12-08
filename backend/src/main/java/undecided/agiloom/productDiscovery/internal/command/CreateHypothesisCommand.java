package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説作成コマンド（UC-DIS-010）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateHypothesisCommand {
  @NonNull private SnowflakeId issueId;

  @NonNull private String title;

  @Nullable private String hypothesisContent;

  @NonNull private String verificationMethod;
}
