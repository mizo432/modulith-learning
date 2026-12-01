package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ階層解除コマンド（UC-BL-011）。
 */
@Builder
record RemoveBacklogHierarchyCommand(
    @NonNull SnowflakeId parentItemId,
    @NonNull SnowflakeId childItemId,
    @NonNull SnowflakeId actorEmployeeId) {}
