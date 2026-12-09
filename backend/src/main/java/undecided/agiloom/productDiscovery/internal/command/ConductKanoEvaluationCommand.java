package undecided.agiloom.productDiscovery.internal.command;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import undecided.agiloom.productDiscovery.spi.KanoResponse;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価実施コマンド（UC-DIS-023）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConductKanoEvaluationCommand {
  @NonNull private SnowflakeId kanoEvaluationId;

  @NonNull private List<KanoResponse> responses;
}
