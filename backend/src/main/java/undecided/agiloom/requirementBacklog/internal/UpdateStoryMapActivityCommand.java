package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Activity更新コマンド（UC-BL-023 第1段）。 */
@Builder
record UpdateStoryMapActivityCommand(
    @NonNull SnowflakeId activityId,
    @NonNull String name,
    @Nullable String description,
    @Nullable SnowflakeId personaId,
    @NonNull SnowflakeId actorEmployeeId) {}
