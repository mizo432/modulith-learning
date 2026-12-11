package undecided.agiloom.sprintExecution.internal.command;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理情報関連付けコマンド（UC-SP-018）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LinkSprintSourceControlInfoCommand {
  private @Nullable SnowflakeId sprintId;
  /** 関連付け先の Sprint Backlog項目のID。 */
  private @Nullable SnowflakeId sprintBacklogItemId;
  /** 選択したソース管理情報の種別（コミット／ブランチ／PR）。 */
  private @Nullable SourceControlLinkType linkType;
  /** 選択したソース管理情報の識別子（コミットSHA、ブランチ名、PR番号）。 */
  private @Nullable String identifier;
  private @Nullable SnowflakeId actorEmployeeId;
}
