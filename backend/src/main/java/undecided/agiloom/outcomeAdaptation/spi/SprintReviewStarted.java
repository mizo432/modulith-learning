package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-001「Sprint Reviewが開始された」（UC-SR-001 後置条件3）。
 *
 * @param sprintReviewId 開始した Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param startedBy 開始した従業員の ID（UC-SR-001 制約3 により PO または SM）
 * @param startedAt 開始日時
 */
public record SprintReviewStarted(
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    SnowflakeId startedBy,
    LocalDateTime startedAt) {}
