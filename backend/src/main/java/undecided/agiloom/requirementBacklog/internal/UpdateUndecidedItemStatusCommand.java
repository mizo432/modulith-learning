package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 未決定事項状態更新コマンド（UC-BL-034）。
 */
@Builder
record UpdateUndecidedItemStatusCommand(
    @NonNull SnowflakeId undecidedItemId,
    @NonNull UndecidedItemStatus targetStatus,
    @Nullable String decisionContent,
    @Nullable String rejectionReason,
    @NonNull SnowflakeId actorEmployeeId) {}
