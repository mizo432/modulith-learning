package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Activity追加コマンド（UC-BL-023 第1段）。 */
@Builder
record AddStoryMapActivityCommand(
    @NonNull SnowflakeId storyMapId,
    @NonNull String name,
    @Nullable String description,
    @Nullable SnowflakeId personaId,
    @NonNull SnowflakeId actorEmployeeId) {}
