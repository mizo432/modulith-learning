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
class FeedbackResponse {
  private SnowflakeId id;
  private String scrumTeamId;
  private String content;
  private Integer rating;
  private String problemId;
  private String category;
  private String status;
  private String handlingReason;
  private String submitterEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
