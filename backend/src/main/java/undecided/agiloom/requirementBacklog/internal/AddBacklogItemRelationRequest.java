package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class AddBacklogItemRelationRequest {
  @NotNull private String targetItemId;
  @NotNull private BacklogItemRelationType relationType;
  private String description;
  @NotNull private SnowflakeId actorEmployeeId;
}
