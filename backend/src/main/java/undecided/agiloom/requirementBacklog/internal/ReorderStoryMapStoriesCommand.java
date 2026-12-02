package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Story並べ替えコマンド（UC-BL-023 第1段）。placementIdsは表示順に並べる。 */
@Builder
record ReorderStoryMapStoriesCommand(
    @NonNull SnowflakeId taskId,
    @NonNull List<SnowflakeId> placementIds,
    @NonNull SnowflakeId actorEmployeeId) {}
