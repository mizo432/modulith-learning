package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Release Slice追加コマンド（UC-BL-023 第2段）。 */
@Builder
record AddStoryMapReleaseSliceCommand(@NonNull SnowflakeId storyMapId, @NonNull String name, @Nullable String description, @NonNull SnowflakeId actorEmployeeId) {}
