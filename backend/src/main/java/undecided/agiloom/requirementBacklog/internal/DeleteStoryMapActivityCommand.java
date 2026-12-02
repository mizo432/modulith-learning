package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Activity削除コマンド（UC-BL-023 第1段）。 */
@Builder
record DeleteStoryMapActivityCommand(
    @NonNull SnowflakeId activityId, @NonNull SnowflakeId actorEmployeeId) {}
