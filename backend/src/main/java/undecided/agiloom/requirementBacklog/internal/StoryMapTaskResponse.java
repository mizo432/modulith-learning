package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Taskレスポンス（UC-BL-023 第1段）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class StoryMapTaskResponse {
  private SnowflakeId id;
  private String activityId;
  private String name;
  private String description;
  private String expectedOutcome;
  private String painPoint;
  private String opportunity;
  private int displayOrder;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
