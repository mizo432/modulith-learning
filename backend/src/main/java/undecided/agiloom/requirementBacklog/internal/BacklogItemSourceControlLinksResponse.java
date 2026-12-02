package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ項目のソース管理情報リンク一覧のレスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class BacklogItemSourceControlLinksResponse {
  private SnowflakeId backlogItemId;
  private List<SourceControlLinkResponse> links;
}
