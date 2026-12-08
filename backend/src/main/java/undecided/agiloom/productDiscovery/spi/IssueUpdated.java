package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題が更新されたことを表すイベント（EVT-DIS-006）。
 *
 * @param issueId 更新された課題のID
 * @param title 課題名
 * @param background 背景（任意）
 * @param impact 影響（任意）
 * @param reporter 報告者（任意、更新対象外）
 * @param status 更新後の状態
 * @param occurredAt イベントの発生日時
 */
public record IssueUpdated(
    SnowflakeId issueId,
    String title,
    @Nullable String background,
    @Nullable String impact,
    @Nullable String reporter,
    IssueStatus status,
    LocalDateTime occurredAt) {}
