package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueStatus;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueUrgency;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題更新コマンド（UC-BL-002）。
 */
@Builder
record UpdateRegisteredIssueCommand(
    @NonNull SnowflakeId issueId,
    @NonNull String title,
    @NonNull String details,
    @Nullable String impact,
    @Nullable String background,
    @NonNull RegisteredIssueStatus status,
    @Nullable RegisteredIssueUrgency urgency,
    @NonNull SnowflakeId actorEmployeeId) {}
