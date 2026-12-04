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
class RegisteredIssueResponse {
  private SnowflakeId id;
  private String scrumTeamId;
  private String title;
  private String details;
  @Nullable private String impact;
  @Nullable private String background;
  private String status;
  @Nullable private String urgency;
  private String registrantEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
