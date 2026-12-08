package undecided.agiloom.productDiscovery.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題更新コマンド（UC-DIS-008）。報告者は更新対象外のため持たない。課題名・状態の必須チェックはサービスで行う。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateIssueCommand {
  @NonNull private SnowflakeId issueId;

  @Nullable private String title;

  @Nullable private String background;

  @Nullable private String impact;

  @Nullable private IssueStatus status;
}
