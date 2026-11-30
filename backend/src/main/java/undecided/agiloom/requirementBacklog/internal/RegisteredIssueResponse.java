package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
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
  private String impact;
  private String background;
  private String status;
  private String urgency;
  private String registrantEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
