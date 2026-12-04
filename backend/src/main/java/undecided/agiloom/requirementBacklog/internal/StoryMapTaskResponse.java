package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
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
  @Nullable private String description;
  @Nullable private String expectedOutcome;
  @Nullable private String painPoint;
  @Nullable private String opportunity;
  private int displayOrder;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
