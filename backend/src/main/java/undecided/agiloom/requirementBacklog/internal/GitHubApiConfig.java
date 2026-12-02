package undecided.agiloom.requirementBacklog.internal;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import undecided.supporting.http.LoggingClientHttpRequestInterceptor;

/**
 * ES-03（GitHub API）連携の設定（UC-BL-025、Issue #1131）。
 *
 * <p>ベース URL は {@code agiloom.source-control.github-api-base-url} で変更でき、GitHub Enterprise 等にも向けられます。
 * 外部通信のタイムアウトは接続5秒・読み取り15秒とします。
 */
@Configuration
class GitHubApiConfig {

  @Bean("gitHubRestClient")
  RestClient gitHubRestClient(
      @Value("${agiloom.source-control.github-api-base-url:https://api.github.com}")
          String baseUrl) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofSeconds(5));
    requestFactory.setReadTimeout(Duration.ofSeconds(15));
    return RestClient.builder()
        .baseUrl(baseUrl)
        .requestFactory(requestFactory)
        .requestInterceptor(new LoggingClientHttpRequestInterceptor())
        .build();
  }

  @Bean
  GitHubSourceControlClient gitHubSourceControlClient(
      @Qualifier("gitHubRestClient") RestClient gitHubRestClient) {
    return new GitHubSourceControlClient(gitHubRestClient);
  }
}
