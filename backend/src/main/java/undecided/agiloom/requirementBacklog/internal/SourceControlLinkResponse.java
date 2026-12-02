package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理情報リンク1件分の表示情報。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class SourceControlLinkResponse {
  private SnowflakeId linkId;
  private SourceControlLinkType linkType;
  private String linkTypeLabel;
  private String identifier;
  private String url;
  private String title;
  private SnowflakeId linkedBy;
  private LocalDateTime createdAt;
}
