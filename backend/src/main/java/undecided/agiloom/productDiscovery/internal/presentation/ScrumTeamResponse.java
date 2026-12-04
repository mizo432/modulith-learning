package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScrumTeamResponse {
  private SnowflakeId id;
  private String name;
  private String businessDomain;
  @Nullable private SnowflakeId poEmployeeId;
  @Nullable private String poName;
  @Nullable private SnowflakeId smEmployeeId;
  @Nullable private String smName;
  private List<SnowflakeId> memberEmployeeIds;
  private List<SnowflakeId> stakeholderEmployeeIds;
  @Nullable private String productId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
