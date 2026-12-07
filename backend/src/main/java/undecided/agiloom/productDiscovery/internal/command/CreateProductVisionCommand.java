package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;

/** Product Vision作成コマンド（UC-DIS-001）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateProductVisionCommand {
  @NonNull private String targetUsers;

  @NonNull private String problem;

  @NonNull private String futureVision;
}
