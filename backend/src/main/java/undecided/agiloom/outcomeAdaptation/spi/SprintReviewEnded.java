package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-013「Sprint Reviewが終了された」（UC-SR-013 後置条件3）。
 *
 * <p>終了後の状態は常に完了（COMPLETED）のため、状態は属性に持たない。
 *
 * @param sprintReviewId 終了した Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param endedBy 終了した従業員の ID（UC-SR-013 制約1 により PO または SM）
 * @param endedAt 終了日時
 */
public record SprintReviewEnded(
    SnowflakeId sprintReviewId, SnowflakeId sprintId, SnowflakeId endedBy, LocalDateTime endedAt) {}
