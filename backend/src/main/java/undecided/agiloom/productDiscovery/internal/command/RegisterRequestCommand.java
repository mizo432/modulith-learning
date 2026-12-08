package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 要望登録コマンド（UC-DIS-013）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequestCommand {
  @NonNull private SnowflakeId issueId;

  @NonNull private String title;

  @NonNull private String content;

  @Nullable private String submitter;
}
