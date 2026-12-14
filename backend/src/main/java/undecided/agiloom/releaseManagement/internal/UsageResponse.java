package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.agiloom.releaseManagement.spi.UsageStatus;

/**
 * 利用状況のレスポンス。利用状況確認（UC-AD-009）の 201 の応答と、登録内容の参照の応答に使う。ID は JavaScript の Number 精度対策の
 * ため文字列で返す。
 *
 * @param id 利用状況の ID
 * @param featureName 機能名
 * @param periodStart 測定期間開始
 * @param periodEnd 測定期間終了
 * @param usageCount 利用頻度（未設定なら null）
 * @param activeUserCount アクティブユーザー数（未設定なら null）
 * @param accessTrend アクセス傾向（未設定なら null）
 * @param averageUsageMinutes 平均利用時間（分、未設定なら null）
 * @param status 状態（コード値）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時（未設定なら null）
 */
record UsageResponse(
    String id,
    String featureName,
    LocalDate periodStart,
    LocalDate periodEnd,
    @Nullable Integer usageCount,
    @Nullable Integer activeUserCount,
    @Nullable String accessTrend,
    @Nullable Double averageUsageMinutes,
    UsageStatus status,
    LocalDateTime createdAt,
    @Nullable LocalDateTime updatedAt) {

  static UsageResponse from(Usage usage) {
    return new UsageResponse(
        ResponseIds.of(usage.getId()),
        usage.getFeatureName(),
        usage.getPeriodStart(),
        usage.getPeriodEnd(),
        usage.getUsageCount(),
        usage.getActiveUserCount(),
        usage.getAccessTrend(),
        usage.getAverageUsageMinutes(),
        usage.getStatus(),
        usage.getCreatedAt(),
        usage.getUpdatedAt());
  }
}
