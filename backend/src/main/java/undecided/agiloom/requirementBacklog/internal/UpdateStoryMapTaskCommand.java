package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Task更新コマンド（UC-BL-023 第1段）。targetActivityIdが現在の所属と異なる場合はActivity間を移動する。 */
@Builder
record UpdateStoryMapTaskCommand(
    @NonNull SnowflakeId taskId,
    @NonNull String name,
    @Nullable String description,
    @Nullable String expectedOutcome,
    @Nullable String painPoint,
    @Nullable String opportunity,
    @NonNull SnowflakeId targetActivityId,
    @NonNull SnowflakeId actorEmployeeId) {}
