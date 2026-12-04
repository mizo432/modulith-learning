package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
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
  @Nullable private String seriesId;
  private String mapName;
  @Nullable private String description;
  private String status;
  private String statusLabel;
  @Nullable private String mapVersion;
  private String creatorEmployeeId;
  @Nullable private String updatedByEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
