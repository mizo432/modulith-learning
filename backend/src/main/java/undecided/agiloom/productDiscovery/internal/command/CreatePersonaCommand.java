package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;

/** ペルソナ作成コマンド（UC-DIS-017）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreatePersonaCommand {
  @NonNull private String name;

  @NonNull private String userProfile;

  private String needs;

  private String usageContext;

  private String assumptions;

  private String rationale;
}
