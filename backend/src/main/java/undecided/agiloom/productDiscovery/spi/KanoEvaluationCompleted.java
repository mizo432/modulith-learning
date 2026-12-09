package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano評価が完了したことを表すイベント（EVT-DIS-018）。
 *
 * @param kanoEvaluationId 評価された Kano評価（質問票）のID
 * @param requestId 関連する要望のID
 * @param responseCount 収集した回答数
 * @param classification 分類結果
 * @param occurredAt イベントの発生日時
 */
public record KanoEvaluationCompleted(
    SnowflakeId kanoEvaluationId,
    SnowflakeId requestId,
    int responseCount,
    KanoClassification classification,
    LocalDateTime occurredAt) {}
