package undecided.agiloom.outcomeAdaptation.internal;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック対応方針決定コマンド（UC-SR-009）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param feedbackId 対応方針を決めるフィードバックの ID
 * @param actorEmployeeId 決定する従業員の ID（チームの PO であることを検証する）
 * @param disposition 対応方針
 * @param reason 判断理由
 * @param confirmationTarget 確認対象者（NEED_INFO のときだけ指定する）
 * @param confirmationItems 確認事項（NEED_INFO のときだけ指定する）
 */
record DecideReviewFeedbackDispositionCommand(
    SnowflakeId sprintId,
    SnowflakeId feedbackId,
    SnowflakeId actorEmployeeId,
    ReviewFeedbackDispositionType disposition,
    String reason,
    @Nullable String confirmationTarget,
    @Nullable String confirmationItems) {}
