package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Release Slice割り当ての解除コマンド（UC-BL-023 第2段）。 */
@Builder
record RemoveReleaseSliceStoryCommand(@NonNull SnowflakeId assignmentId, @NonNull SnowflakeId actorEmployeeId) {}
