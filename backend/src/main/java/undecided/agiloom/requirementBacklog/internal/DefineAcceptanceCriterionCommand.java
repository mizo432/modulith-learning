package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 受入条件定義コマンド（UC-BL-015）。
 */
@Builder
record DefineAcceptanceCriterionCommand(
    @NonNull SnowflakeId backlogItemId,
    @NonNull String conditionName,
    @NonNull String description,
    @Nullable String scenario,
    @Nullable String expectedResult,
    @NonNull SnowflakeId actorEmployeeId) {}
