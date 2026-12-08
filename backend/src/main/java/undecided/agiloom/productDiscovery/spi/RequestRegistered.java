package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 要望が登録されたことを表すイベント（EVT-DIS-009）。
 *
 * @param requestId 登録された要望のID
 * @param issueId 関連する課題のID
 * @param title 要望名
 * @param content 詳細
 * @param submitter 提出者（任意）
 * @param occurredAt イベントの発生日時
 */
public record RequestRegistered(
    SnowflakeId requestId,
    SnowflakeId issueId,
    String title,
    String content,
    @Nullable String submitter,
    LocalDateTime occurredAt) {}
