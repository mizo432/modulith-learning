package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 業務ルール登録コマンド（UC-BL-014）。
 */
@Builder
record RegisterBusinessRuleCommand(
    @NonNull SnowflakeId backlogItemId,
    @Nullable String content,
    @Nullable String exception,
    @Nullable String acceptanceCriteria,
    @NonNull SnowflakeId actorEmployeeId) {}
