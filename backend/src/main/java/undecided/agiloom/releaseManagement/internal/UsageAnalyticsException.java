package undecided.agiloom.releaseManagement.internal;

/**
 * ES-07（分析システム）からの利用状況の取得や、その応答に失敗したことを表す例外（UC-AD-009 代替フロー3a）。
 *
 * <p>API では 502 として返し、利用者が再試行する。400・409 に変換されないよう、{@link IllegalArgumentException}・
 * {@link IllegalStateException} は継承しない。
 */
class UsageAnalyticsException extends RuntimeException {

  UsageAnalyticsException(String message) {
    super(message);
  }

  UsageAnalyticsException(String message, Throwable cause) {
    super(message, cause);
  }
}
