package undecided.agiloom.releaseManagement.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ES-07（分析システム）から利用状況を取得するクライアントの設定（UC-AD-009 制約1・2）。
 *
 * <p>接続先は {@code agiloom.usage-analytics.base-url}、API キーは {@code agiloom.usage-analytics.api-key} で設定する。外部通信の
 * タイムアウトは {@link ExternalRestClients} に従う。
 */
@Configuration
class UsageAnalyticsClientConfig {

  @Bean
  UsageAnalyticsClient usageAnalyticsClient(
      @Value("${agiloom.usage-analytics.base-url:http://localhost:8091}") String baseUrl,
      @Value("${agiloom.usage-analytics.api-key:}") String apiKey) {
    return new UsageAnalyticsClient(ExternalRestClients.create(baseUrl), apiKey);
  }
}
