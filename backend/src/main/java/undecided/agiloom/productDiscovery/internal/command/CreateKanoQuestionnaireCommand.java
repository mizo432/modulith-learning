package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano質問票作成コマンド（UC-DIS-022）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateKanoQuestionnaireCommand {
  @NonNull private SnowflakeId requestId;

  @Nullable private String questionId;

  @NonNull private String functionalQuestion;

  @NonNull private String nonFunctionalQuestion;
}
