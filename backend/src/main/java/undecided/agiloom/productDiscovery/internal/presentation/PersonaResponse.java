package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** ペルソナレスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonaResponse {
  private SnowflakeId id;
  private String name;
  private String userProfile;
  private String needs;
  private String usageContext;
  private String assumptions;
  private String rationale;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
