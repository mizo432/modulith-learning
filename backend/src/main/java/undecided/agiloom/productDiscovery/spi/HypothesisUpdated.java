package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説が更新されたことを表すイベント（EVT-DIS-008）。
 *
 * @param hypothesisId 更新された仮説のID
 * @param issueId 関連する課題のID
 * @param title 仮説名
 * @param hypothesisContent 仮説内容
 * @param verificationMethod 検証方法
 * @param status 状態
 * @param occurredAt イベントの発生日時
 */
public record HypothesisUpdated(
    SnowflakeId hypothesisId,
    SnowflakeId issueId,
    String title,
    @Nullable String hypothesisContent,
    String verificationMethod,
    HypothesisStatus status,
    LocalDateTime occurredAt) {}
