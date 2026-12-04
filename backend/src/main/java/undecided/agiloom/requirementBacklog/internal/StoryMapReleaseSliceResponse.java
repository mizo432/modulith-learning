package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Release Sliceレスポンス（UC-BL-023 第2段）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class StoryMapReleaseSliceResponse {
  private SnowflakeId id;
  private String storyMapId;
  private String name;
  @Nullable private String description;
  private int displayOrder;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
