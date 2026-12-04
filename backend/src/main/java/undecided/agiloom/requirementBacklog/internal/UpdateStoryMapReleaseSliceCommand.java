package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Release Slice更新コマンド（UC-BL-023 第2段）。 */
@Builder
record UpdateStoryMapReleaseSliceCommand(@NonNull SnowflakeId sliceId, @NonNull String name, @Nullable String description, @NonNull SnowflakeId actorEmployeeId) {}
