package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-006「利用状況が確認された」（UC-AD-009 後置条件）。
 *
 * <p>EVT 属性一覧の usageId・機能名・測定期間開始・測定期間終了・利用頻度・アクティブユーザー数・アクセス傾向を持つ。
 *
 * @param usageId 登録した利用状況の ID
 * @param featureName 機能名
 * @param periodStart 測定期間開始
 * @param periodEnd 測定期間終了
 * @param usageCount 利用頻度（未設定なら null）
 * @param activeUserCount アクティブユーザー数（未設定なら null）
 * @param accessTrend アクセス傾向（未設定なら null）
 */
public record UsageChecked(
    SnowflakeId usageId,
    String featureName,
    LocalDate periodStart,
    LocalDate periodEnd,
    @Nullable Integer usageCount,
    @Nullable Integer activeUserCount,
    @Nullable String accessTrend) {}
