package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Task削除コマンド（UC-BL-023 第1段）。 */
@Builder
record DeleteStoryMapTaskCommand(
    @NonNull SnowflakeId taskId, @NonNull SnowflakeId actorEmployeeId) {}
