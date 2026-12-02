package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Task追加コマンド（UC-BL-023 第1段）。 */
@Builder
record AddStoryMapTaskCommand(
    @NonNull SnowflakeId activityId,
    @NonNull String name,
    @Nullable String description,
    @Nullable String expectedOutcome,
    @Nullable String painPoint,
    @Nullable String opportunity,
    @NonNull SnowflakeId actorEmployeeId) {}
