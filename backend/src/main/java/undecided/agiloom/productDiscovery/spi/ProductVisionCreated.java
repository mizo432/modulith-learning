package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Product Visionが作成されたことを表すイベント（EVT-DIS-001）。
 *
 * @param productVisionId 作成されたProduct VisionのID
 * @param targetUsers 対象者
 * @param problem 課題
 * @param futureVision 目指す将来像
 * @param occurredAt イベントの発生日時
 */
public record ProductVisionCreated(
    SnowflakeId productVisionId,
    String targetUsers,
    String problem,
    String futureVision,
    LocalDateTime occurredAt) {}
