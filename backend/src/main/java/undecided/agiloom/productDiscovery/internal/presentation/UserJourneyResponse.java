package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** ユーザージャーニーレスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserJourneyResponse {
  private SnowflakeId id;
  private SnowflakeId personaId;
  private String title;
  @Nullable private String scene;
  private String action;
  private String problem;
  @Nullable private String emotion;
  @Nullable private String opportunity;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
