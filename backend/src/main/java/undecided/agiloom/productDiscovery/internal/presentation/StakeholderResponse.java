package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** ステークホルダーレスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StakeholderResponse {
  private SnowflakeId id;
  private String name;
  @Nullable private String organization;
  @Nullable private String interest;
  @Nullable private String impactScope;
  private String contactMethod;
  private LocalDateTime registeredAt;
  private LocalDateTime updatedAt;
}
