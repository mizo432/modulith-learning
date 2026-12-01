package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ階層設定リクエスト（UC-BL-011）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class SetBacklogHierarchyRequest {
  @NotNull private List<String> childItemIds;
  @NotNull private SnowflakeId actorEmployeeId;
}
