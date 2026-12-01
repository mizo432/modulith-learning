package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リファインメント完了コマンド（UC-BL-018）。
 */
@Builder
record CompleteBacklogRefinementCommand(
    @NonNull SnowflakeId backlogItemId, @NonNull SnowflakeId actorEmployeeId) {}
