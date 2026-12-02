package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map削除コマンド（UC-BL-023 第1段）。 */
@Builder
record DeleteStoryMapCommand(
    @NonNull SnowflakeId storyMapId, @NonNull SnowflakeId actorEmployeeId) {}
