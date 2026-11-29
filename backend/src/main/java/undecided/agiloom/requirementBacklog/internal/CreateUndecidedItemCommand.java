package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemCategory;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 未決定事項登録コマンド（UC-BL-033）。
 */
@Builder
record CreateUndecidedItemCommand(
    @NonNull SnowflakeId scrumTeamId,
    @NonNull String title,
    @Nullable UndecidedItemCategory category,
    @Nullable String details,
    @NonNull SnowflakeId actorEmployeeId) {}
