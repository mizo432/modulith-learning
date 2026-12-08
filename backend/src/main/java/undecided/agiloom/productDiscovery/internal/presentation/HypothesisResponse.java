package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説レスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HypothesisResponse {
  private SnowflakeId id;
  private SnowflakeId issueId;
  private String title;
  @Nullable private String hypothesisContent;
  private String verificationMethod;
  private HypothesisStatus status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
