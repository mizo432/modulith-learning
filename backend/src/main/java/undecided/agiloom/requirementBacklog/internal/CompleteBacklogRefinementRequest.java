package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** リファインメント完了リクエスト（UC-BL-018）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class CompleteBacklogRefinementRequest {
  @NotNull private SnowflakeId actorEmployeeId;
}
