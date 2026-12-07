package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題レスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IssueResponse {
  private SnowflakeId id;
  private String title;
  @Nullable private String background;
  @Nullable private String impact;
  @Nullable private String reporter;
  private IssueStatus status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
