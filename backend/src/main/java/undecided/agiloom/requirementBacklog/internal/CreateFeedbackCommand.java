package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.FeedbackCategory;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック登録コマンド（UC-BL-004）。
 */
@Builder
record CreateFeedbackCommand(
    @NonNull SnowflakeId scrumTeamId,
    @NonNull String content,
    @Nullable Integer rating,
    @Nullable SnowflakeId problemId,
    @Nullable FeedbackCategory category,
    @NonNull SnowflakeId actorEmployeeId) {}
