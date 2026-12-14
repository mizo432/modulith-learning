package undecided.agiloom.releaseManagement.internal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import undecided.agiloom.releaseManagement.spi.Usage;

/**
 * ES-07（分析システム）から利用状況を取得するクライアント（UC-AD-009 基本フロー3、制約1・2）。
 *
 * <p>ES-07 の製品と API は RDRA に定義されていないため、次の汎用契約を仮定する（docs/plans/issue-782-plan.md W8）。
 * {@code GET /usages?featureName=…&periodStart=yyyy-MM-dd&periodEnd=yyyy-MM-dd} に API キーを {@code X-API-Key} ヘッダーで
 * 送り、{@code {usageCount, activeUserCount, accessTrend, averageUsageMinutes}}（いずれも任意）を受け取る。
 *
 * <p>非 2xx 応答・通信失敗・本文のない応答は {@link UsageAnalyticsException} に包んで投げる。値はそのまま返し、利用状況として記録
 * できるかの判定は {@link Usage#complete} が担う（不正な値は呼び出し側が 502 に分類する）。
 * 例外メッセージに API キーは含めない。
 */
class UsageAnalyticsClient {

  private static final String API_KEY_HEADER = "X-API-Key";

  private final RestClient restClient;
  private final @Nullable String apiKey;

  /**
   * @param restClient ES-07 のベース URL を設定した RestClient
   * @param apiKey ES-07 への接続に使う API キー（UC 制約2）。null や空白の場合は API キーのヘッダーを送らない
   */
  UsageAnalyticsClient(RestClient restClient, @Nullable String apiKey) {
    this.restClient = restClient;
    this.apiKey = apiKey;
  }

  /**
   * 機能と測定期間の利用状況を取得する。
   *
   * @throws UsageAnalyticsException ES-07 への接続や応答に失敗した場合、または応答に本文がない場合
   */
  UsageAnalyticsResult fetchUsage(String featureName, LocalDate periodStart, LocalDate periodEnd) {
    UsagePayload payload;
    try {
      payload =
          restClient
              .get()
              .uri(
                  uriBuilder ->
                      uriBuilder
                          .path("/usages")
                          .queryParam("featureName", "{featureName}")
                          .queryParam("periodStart", "{periodStart}")
                          .queryParam("periodEnd", "{periodEnd}")
                          .build(featureName, periodStart.toString(), periodEnd.toString()))
              .accept(MediaType.APPLICATION_JSON)
              .headers(
                  headers -> {
                    if (apiKey != null && !apiKey.isBlank()) {
                      headers.set(API_KEY_HEADER, apiKey);
                    }
                  })
              .retrieve()
              .body(UsagePayload.class);
    } catch (RestClientResponseException ex) {
      throw new UsageAnalyticsException("ES-07 API error: " + ex.getStatusCode(), ex);
    } catch (RestClientException ex) {
      throw new UsageAnalyticsException("ES-07 API connection failed", ex);
    }
    if (payload == null) {
      throw new UsageAnalyticsException("ES-07 API returned no body");
    }
    return new UsageAnalyticsResult(
        payload.usageCount(),
        payload.activeUserCount(),
        payload.accessTrend(),
        payload.averageUsageMinutes());
  }

  /** ES-07 の応答本文。 */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record UsagePayload(
      @Nullable Integer usageCount,
      @Nullable Integer activeUserCount,
      @Nullable String accessTrend,
      @Nullable Double averageUsageMinutes) {}
}
