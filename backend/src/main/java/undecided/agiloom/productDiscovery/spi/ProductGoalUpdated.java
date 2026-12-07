package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDate;
import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Product Goalが更新されたことを表すイベント（EVT-DIS-004）。
 *
 * @param productGoalId 更新されたProduct GoalのID
 * @param productVisionId 所属するProduct VisionのID
 * @param title 目標名
 * @param description 目標説明
 * @param startDate 開始日
 * @param endDate 終了日
 * @param status 状態
 * @param occurredAt イベントの発生日時
 */
public record ProductGoalUpdated(
    SnowflakeId productGoalId,
    SnowflakeId productVisionId,
    String title,
    String description,
    LocalDate startDate,
    LocalDate endDate,
    ProductGoalStatus status,
    LocalDateTime occurredAt) {}
