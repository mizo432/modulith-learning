package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ階層解除リクエスト（UC-BL-011）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class RemoveBacklogHierarchyRequest {
  @NotNull private SnowflakeId actorEmployeeId;
}
