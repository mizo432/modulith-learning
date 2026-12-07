package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/** 課題登録コマンド（UC-DIS-007）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterIssueCommand {
  @NonNull private String title;

  @Nullable private String background;

  @Nullable private String impact;

  @Nullable private String reporter;
}
