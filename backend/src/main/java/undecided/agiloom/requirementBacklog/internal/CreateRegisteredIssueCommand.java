package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueUrgency;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題登録コマンド（UC-BL-001）。
 */
@Builder
record CreateRegisteredIssueCommand(
    @NonNull SnowflakeId scrumTeamId,
    @NonNull String title,
    @NonNull String details,
    @Nullable String impact,
    @Nullable String background,
    @Nullable RegisteredIssueUrgency urgency,
    @NonNull SnowflakeId actorEmployeeId) {}
