package undecided.agiloom.sprintExecution.internal.query;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import undecided.supporting.http.LoggingClientHttpRequestInterceptor;

/**
 * ES-04（CI/CD パイプライン）連携の設定（UC-SP-019、Issue #1076）。
 *
 * <p>接続先は {@code agiloom.ci-cd.base-url}、アクセストークンは {@code agiloom.ci-cd.access-token} で与える
 * （UC 制約2「ES-04 への接続権限」）。ES-04 の正体が未定義のため、既定の接続先は仮の値とする。
 * 外部通信のタイムアウトは接続5秒・読み取り15秒とする。
 */
@Configuration
class CiCdPipelineClientConfig {

  @Bean
  CiCdPipelineClient ciCdPipelineClient(
      @Value("${agiloom.ci-cd.base-url:http://localhost:8090}") String baseUrl,
      @Value("${agiloom.ci-cd.access-token:}") String accessToken) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofSeconds(5));
    requestFactory.setReadTimeout(Duration.ofSeconds(15));
    RestClient restClient =
        RestClient.builder()
            .baseUrl(baseUrl)
            .requestFactory(requestFactory)
            .requestInterceptor(new LoggingClientHttpRequestInterceptor())
            .build();
    return new CiCdPipelineClient(restClient, accessToken);
  }
}
