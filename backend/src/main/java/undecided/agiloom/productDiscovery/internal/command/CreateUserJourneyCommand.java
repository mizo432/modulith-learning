package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** ユーザージャーニー作成コマンド（UC-DIS-019）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateUserJourneyCommand {
  @NonNull private SnowflakeId personaId;

  @NonNull private String title;

  @Nullable private String scene;

  @NonNull private String action;

  @NonNull private String problem;

  @Nullable private String emotion;

  @Nullable private String opportunity;
}
