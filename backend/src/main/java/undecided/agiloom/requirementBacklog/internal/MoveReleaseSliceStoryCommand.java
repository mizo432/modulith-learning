package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Release Slice割り当ての移動コマンド（UC-BL-023 第2段）。 */
@Builder
record MoveReleaseSliceStoryCommand(@NonNull SnowflakeId assignmentId, @NonNull SnowflakeId targetSliceId, @NonNull SnowflakeId actorEmployeeId) {}
