package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題が登録されたことを表すイベント（EVT-DIS-005）。
 *
 * @param issueId 登録された課題のID
 * @param title 課題名
 * @param background 背景（任意）
 * @param impact 影響（任意）
 * @param reporter 報告者（任意）
 * @param occurredAt イベントの発生日時
 */
public record IssueRegistered(
    SnowflakeId issueId,
    String title,
    @Nullable String background,
    @Nullable String impact,
    @Nullable String reporter,
    LocalDateTime occurredAt) {}
