package undecided.agiloom.requirementBacklog.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class AddBacklogItemRelationCommand {
  @NonNull private SnowflakeId sourceItemId;
  @NonNull private SnowflakeId targetItemId;
  @NonNull private BacklogItemRelationType relationType;
  private String description;
  @NonNull private SnowflakeId actorEmployeeId;
}
