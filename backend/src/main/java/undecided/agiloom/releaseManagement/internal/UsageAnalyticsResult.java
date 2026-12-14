package undecided.agiloom.releaseManagement.internal;

import org.jspecify.annotations.Nullable;

/**
 * ES-07（分析システム）から取得した利用状況（UC-AD-009 基本フロー3）。どの値も ES-07 が返さなければ null。
 *
 * @param usageCount 利用頻度
 * @param activeUserCount アクティブユーザー数
 * @param accessTrend アクセス傾向
 * @param averageUsageMinutes 平均利用時間（分）
 */
record UsageAnalyticsResult(
    @Nullable Integer usageCount,
    @Nullable Integer activeUserCount,
    @Nullable String accessTrend,
    @Nullable Double averageUsageMinutes) {}
