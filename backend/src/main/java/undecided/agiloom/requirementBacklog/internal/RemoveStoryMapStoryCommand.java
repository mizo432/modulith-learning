package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Story配置削除コマンド（UC-BL-023 第1段）。 */
@Builder
record RemoveStoryMapStoryCommand(
    @NonNull SnowflakeId placementId, @NonNull SnowflakeId actorEmployeeId) {}
