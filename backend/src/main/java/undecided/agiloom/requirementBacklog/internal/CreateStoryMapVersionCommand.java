package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Mapの新しいバージョン作成コマンド（UC-BL-023 第4段）。 */
@Builder
record CreateStoryMapVersionCommand(
    @NonNull SnowflakeId storyMapId, @NonNull SnowflakeId actorEmployeeId) {}
