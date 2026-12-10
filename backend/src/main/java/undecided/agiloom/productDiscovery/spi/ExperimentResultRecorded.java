package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 実験結果が記録されたことを表すイベント（EVT-DIS-020）。
 *
 * @param experimentPlanId 結果を記録した実験計画のID
 * @param hypothesisId 関連する仮説のID
 * @param result 実施結果
 * @param learning 学び
 * @param occurredAt イベントの発生日時
 */
public record ExperimentResultRecorded(
    SnowflakeId experimentPlanId,
    SnowflakeId hypothesisId,
    String result,
    @Nullable String learning,
    LocalDateTime occurredAt) {}
