package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Activityレスポンス（UC-BL-023 第1段）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class StoryMapActivityResponse {
  private SnowflakeId id;
  private String storyMapId;
  private String name;
  @Nullable private String description;
  @Nullable private String personaId;
  private int displayOrder;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
