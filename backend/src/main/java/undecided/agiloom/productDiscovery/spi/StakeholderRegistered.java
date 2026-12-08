package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ステークホルダーが登録されたことを表すイベント（EVT-DIS-010）。
 *
 * @param stakeholderId 登録されたステークホルダーのID
 * @param name 名前
 * @param organization 所属組織（任意）
 * @param interest 関心事（任意）
 * @param impactScope 影響範囲のカテゴリーコード（任意）
 * @param contactMethod 連絡方法のカテゴリーコード
 * @param occurredAt イベントの発生日時
 */
public record StakeholderRegistered(
    SnowflakeId stakeholderId,
    String name,
    @Nullable String organization,
    @Nullable String interest,
    @Nullable String impactScope,
    String contactMethod,
    LocalDateTime occurredAt) {}
