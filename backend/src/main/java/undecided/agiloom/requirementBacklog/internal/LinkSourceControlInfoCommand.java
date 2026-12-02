package undecided.agiloom.requirementBacklog.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class LinkSourceControlInfoCommand {
  @NonNull private SnowflakeId backlogItemId;
  @NonNull private SourceControlLinkType linkType;
  private String identifier;
  private String url;
  private String title;
  @NonNull private SnowflakeId actorEmployeeId;
}
