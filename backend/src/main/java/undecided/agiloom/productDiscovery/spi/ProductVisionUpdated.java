package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Product Visionが更新されたことを表すイベント（EVT-DIS-002）。
 *
 * @param productVisionId 更新されたProduct VisionのID
 * @param targetUsers 対象者
 * @param problem 課題
 * @param futureVision 目指す将来像
 * @param occurredAt イベントの発生日時
 */
public record ProductVisionUpdated(
    SnowflakeId productVisionId,
    String targetUsers,
    String problem,
    String futureVision,
    LocalDateTime occurredAt) {}
