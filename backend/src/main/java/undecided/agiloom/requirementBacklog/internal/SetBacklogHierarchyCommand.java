package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ階層設定コマンド（UC-BL-011）。
 */
@Builder
record SetBacklogHierarchyCommand(
    @NonNull SnowflakeId parentItemId,
    @NonNull List<SnowflakeId> childItemIds,
    @NonNull SnowflakeId actorEmployeeId) {}
