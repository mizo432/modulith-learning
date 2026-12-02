package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Story配置コマンド（UC-BL-023 第1段）。 */
@Builder
record PlaceStoryMapStoryCommand(
    @NonNull SnowflakeId taskId,
    @NonNull SnowflakeId backlogItemId,
    @NonNull SnowflakeId actorEmployeeId) {}
