package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-BL-004「フィードバックが更新された」イベント（UC-BL-005）。
 *
 * @param feedbackId 更新されたフィードバックのID
 * @param scrumTeamId スクラムチームのID
 * @param status 更新後の対応状況
 * @param handlingReason 判断理由（任意）
 * @param actorEmployeeId 更新した従業員のID
 * @param occurredAt 発生日時
 */
public record FeedbackUpdated(
    @NonNull SnowflakeId feedbackId,
    @NonNull SnowflakeId scrumTeamId,
    @NonNull FeedbackStatus status,
    @Nullable String handlingReason,
    @NonNull SnowflakeId actorEmployeeId,
    @NonNull LocalDateTime occurredAt) {}
