package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Task並べ替えコマンド（UC-BL-023 第1段）。taskIdsは表示順に並べる。 */
@Builder
record ReorderStoryMapTasksCommand(
    @NonNull SnowflakeId activityId,
    @NonNull List<SnowflakeId> taskIds,
    @NonNull SnowflakeId actorEmployeeId) {}
