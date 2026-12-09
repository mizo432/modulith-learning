package undecided.agiloom.productDiscovery.spi;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標が更新されたことを表すイベント（EVT-DIS-016）。属性は SuccessMetricRegistered に揃えます。
 *
 * @param successMetricId 更新された成功指標のID
 * @param productGoalId 所属する Product Goal のID
 * @param name 指標名
 * @param definition 指標の定義
 * @param unit 単位（任意）
 * @param baseline 基準値（任意）
 * @param targetValue 目標値（任意）
 * @param dataSource データ元（任意）
 * @param updateFrequency 更新頻度のカテゴリーコード（任意）
 * @param occurredAt イベントの発生日時
 */
public record SuccessMetricUpdated(
    SnowflakeId successMetricId,
    SnowflakeId productGoalId,
    String name,
    String definition,
    @Nullable String unit,
    @Nullable BigDecimal baseline,
    @Nullable BigDecimal targetValue,
    @Nullable String dataSource,
    @Nullable String updateFrequency,
    LocalDateTime occurredAt) {}
