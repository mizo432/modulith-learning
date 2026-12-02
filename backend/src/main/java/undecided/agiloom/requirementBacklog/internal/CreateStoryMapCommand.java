package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map作成コマンド（UC-BL-023 第1段）。 */
@Builder
record CreateStoryMapCommand(
    @NonNull SnowflakeId scrumTeamId,
    @NonNull SnowflakeId productId,
    @NonNull String mapName,
    @Nullable String description,
    @NonNull SnowflakeId actorEmployeeId) {}
