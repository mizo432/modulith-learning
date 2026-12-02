package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Mapレスポンス（UC-BL-023 第1段）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class StoryMapResponse {
  private SnowflakeId id;
  private String scrumTeamId;
  private String productId;
  private String mapName;
  private String description;
  private String status;
  private String statusLabel;
  private String mapVersion;
  private String creatorEmployeeId;
  private String updatedByEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
