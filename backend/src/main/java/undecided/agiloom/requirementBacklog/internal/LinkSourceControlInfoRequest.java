package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class LinkSourceControlInfoRequest {
  @NotNull private SourceControlLinkType linkType;

  @NotBlank
  @Size(max = BacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH)
  private String identifier;

  @Size(max = BacklogItemSourceControlLink.URL_MAX_LENGTH)
  private String url;

  @Size(max = BacklogItemSourceControlLink.TITLE_MAX_LENGTH)
  private String title;

  @NotNull private SnowflakeId actorEmployeeId;
}
