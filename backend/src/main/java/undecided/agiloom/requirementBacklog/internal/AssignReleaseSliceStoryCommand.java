package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Release SliceへのStory割り当てコマンド（UC-BL-023 第2段）。 */
@Builder
record AssignReleaseSliceStoryCommand(@NonNull SnowflakeId sliceId, @NonNull SnowflakeId backlogItemId, @NonNull SnowflakeId actorEmployeeId) {}
