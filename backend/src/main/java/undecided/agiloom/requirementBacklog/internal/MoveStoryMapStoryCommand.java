package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Story移動コマンド（UC-BL-023 第1段）。配置を別のTaskへ移動する。 */
@Builder
record MoveStoryMapStoryCommand(
    @NonNull SnowflakeId placementId,
    @NonNull SnowflakeId targetTaskId,
    @NonNull SnowflakeId actorEmployeeId) {}
