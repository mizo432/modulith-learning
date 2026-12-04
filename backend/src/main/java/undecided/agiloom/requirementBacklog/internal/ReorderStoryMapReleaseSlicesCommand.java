package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Release Slice並べ替えコマンド（UC-BL-023 第2段）。 */
@Builder
record ReorderStoryMapReleaseSlicesCommand(@NonNull SnowflakeId storyMapId, @NonNull List<SnowflakeId> sliceIds, @NonNull SnowflakeId actorEmployeeId) {}
