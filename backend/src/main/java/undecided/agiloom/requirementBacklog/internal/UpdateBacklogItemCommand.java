package undecided.agiloom.requirementBacklog.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class UpdateBacklogItemCommand {
  @NonNull private SnowflakeId backlogItemId;
  @Nullable private String title;
  @Nullable private String description;
  @Nullable private Integer priority;
  @Nullable private SnowflakeId sprintId;
  @Nullable private Integer value;
}
