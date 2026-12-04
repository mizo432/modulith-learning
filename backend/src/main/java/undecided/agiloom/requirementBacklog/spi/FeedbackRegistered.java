package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバックが登録されたことを示すドメインイベント（EVT-BL-003）。
 *
 * @param feedbackId 登録されたフィードバックID
 * @param scrumTeamId フィードバックが属するスクラムチームID
 * @param content フィードバックの内容
 * @param submitterEmployeeId 提出した従業員ID（操作者）
 * @param rating 評価値（任意）
 * @param category 分類（任意、VAR-BL-08）
 * @param occurredAt 発生日時
 */
public record FeedbackRegistered(
    SnowflakeId feedbackId,
    SnowflakeId scrumTeamId,
    String content,
    SnowflakeId submitterEmployeeId,
    @Nullable Integer rating,
    @Nullable FeedbackCategory category,
    LocalDateTime occurredAt) {}
