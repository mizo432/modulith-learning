package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説が作成されたことを表すイベント（EVT-DIS-007）。
 *
 * @param hypothesisId 作成された仮説のID
 * @param issueId 関連する課題のID
 * @param title 仮説名
 * @param hypothesisContent 仮説内容（任意）
 * @param verificationMethod 検証方法
 * @param occurredAt イベントの発生日時
 */
public record HypothesisCreated(
    SnowflakeId hypothesisId,
    SnowflakeId issueId,
    String title,
    @Nullable String hypothesisContent,
    String verificationMethod,
    LocalDateTime occurredAt) {}
