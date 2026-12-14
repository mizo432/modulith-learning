package undecided.agiloom.releaseManagement.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ES-04（CI/CD パイプライン）へのデプロイ依頼の設定（UC-AD-007 制約1・2）。
 *
 * <p>接続先とアクセストークンは、同じ ES-04 に接続する sprintExecution と同じ {@code agiloom.ci-cd.base-url}・
 * {@code agiloom.ci-cd.access-token} を使う。外部通信のタイムアウトは {@link ExternalRestClients} に従う。sprintExecution の
 * Bean（ciCdPipelineClient）と名前が重ならないよう、Bean のメソッド名を分ける。
 */
@Configuration
class DeployPipelineClientConfig {

  @Bean
  DeployPipelineClient deployPipelineClient(
      @Value("${agiloom.ci-cd.base-url:http://localhost:8090}") String baseUrl,
      @Value("${agiloom.ci-cd.access-token:}") String accessToken) {
    return new DeployPipelineClient(ExternalRestClients.create(baseUrl), accessToken);
  }
}
