package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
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
class DecisionResponse {
  private SnowflakeId id;
  private String scrumTeamId;
  private String content;
  private String rationale;
  private String deciderEmployeeId;
  @Nullable private String impactScope;
  private String recorderEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
