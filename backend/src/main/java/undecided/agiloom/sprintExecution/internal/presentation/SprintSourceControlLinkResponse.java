package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理情報の関連付けのレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SprintSourceControlLinkResponse {
  private String id;
  private String sprintBacklogItemId;
  private SourceControlLinkType linkType;
  private String identifier;
  private @Nullable String title;
  private @Nullable String url;
  private String linkedBy;
  private LocalDateTime createdAt;

  /** 関連付けエンティティから応答を作る。 */
  public static SprintSourceControlLinkResponse from(SprintBacklogItemSourceControlLink link) {
    return SprintSourceControlLinkResponse.builder()
        .id(text(link.getId()))
        .sprintBacklogItemId(text(link.getSprintBacklogItemId()))
        .linkType(link.getLinkType())
        .identifier(link.getIdentifier())
        .title(link.getTitle())
        .url(link.getUrl())
        .linkedBy(text(link.getLinkedBy()))
        .createdAt(link.getCreatedAt())
        .build();
  }

  private static String text(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
