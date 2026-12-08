package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.RequestStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 要望レスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequestResponse {
  private SnowflakeId id;
  private SnowflakeId issueId;
  private String title;
  private String content;
  @Nullable private String submitter;
  private RequestStatus status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
