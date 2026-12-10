package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 実験計画が作成されたことを表すイベント（EVT-DIS-019）。
 *
 * @param experimentPlanId 作成された実験計画のID
 * @param hypothesisId 関連する仮説のID
 * @param title 実験名
 * @param planContent 計画内容（目的・方法・期間）
 * @param occurredAt イベントの発生日時
 */
public record ExperimentPlanCreated(
    SnowflakeId experimentPlanId,
    SnowflakeId hypothesisId,
    String title,
    String planContent,
    LocalDateTime occurredAt) {}
