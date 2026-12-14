package undecided.agiloom.releaseManagement.internal;

import java.time.Duration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import undecided.supporting.http.LoggingClientHttpRequestInterceptor;

/** リリース管理が外部システムに接続する RestClient を作る。外部通信のタイムアウトは接続5秒・読み取り15秒とする。 */
final class ExternalRestClients {

  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
  private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

  private ExternalRestClients() {}

  /** ベース URL・タイムアウト・通信ログを設定した RestClient を返す。 */
  static RestClient create(String baseUrl) {
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
    requestFactory.setReadTimeout(READ_TIMEOUT);
    return RestClient.builder()
        .baseUrl(baseUrl)
        .requestFactory(requestFactory)
        .requestInterceptor(new LoggingClientHttpRequestInterceptor())
        .build();
  }
}
