package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Activity並べ替えコマンド（UC-BL-023 第1段）。activityIdsは表示順に並べる。 */
@Builder
record ReorderStoryMapActivitiesCommand(
    @NonNull SnowflakeId storyMapId,
    @NonNull List<SnowflakeId> activityIds,
    @NonNull SnowflakeId actorEmployeeId) {}
