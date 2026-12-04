package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map公開コマンド（UC-BL-023 第4段）。 */
@Builder
record PublishStoryMapCommand(
    @NonNull SnowflakeId storyMapId, @NonNull SnowflakeId actorEmployeeId) {}
