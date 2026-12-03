package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.FeedbackCategory;
import undecided.agiloom.requirementBacklog.spi.FeedbackStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック更新コマンド（UC-BL-005）。
 */
@Builder
record UpdateFeedbackCommand(
    @NonNull SnowflakeId feedbackId,
    @NonNull FeedbackStatus status,
    @Nullable String handlingReason,
    @Nullable FeedbackCategory category,
    @NonNull SnowflakeId actorEmployeeId) {}
