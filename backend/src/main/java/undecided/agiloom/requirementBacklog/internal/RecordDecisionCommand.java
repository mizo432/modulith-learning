package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 意思決定記録コマンド（UC-BL-022）。
 */
@Builder
record RecordDecisionCommand(
    @NonNull SnowflakeId scrumTeamId,
    @NonNull String content,
    @NonNull String rationale,
    @NonNull SnowflakeId deciderEmployeeId,
    @Nullable String impactScope,
    @NonNull SnowflakeId actorEmployeeId) {}
