package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map更新コマンド（UC-BL-023 第1段）。 */
@Builder
record UpdateStoryMapCommand(
    @NonNull SnowflakeId storyMapId,
    @NonNull String mapName,
    @Nullable String description,
    @NonNull StoryMapStatus status,
    @NonNull SnowflakeId actorEmployeeId) {}
