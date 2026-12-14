package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.net.ConnectException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.agiloom.releaseManagement.spi.DeployResultStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ES-04（CI/CD パイプライン）へのデプロイ依頼クライアントのテスト（UC-AD-007 基本フロー4〜5、代替フロー4a、制約2）。
 *
 * <p>ES-04 の API は RDRA に定義がないため、計画書の確認事項で仮定した契約（{@code POST /deployments}、本文
 * {@code {releasePlanId, environment, version, rollbackProcedure}}、応答 {@code {status, errorMessage}}）で確かめる。
 * ID は外部へ渡す JSON でも文字列にする（AGENTS.md ID の規約）。失敗はすべて {@link DeployPipelineException} に包み、
 * 例外メッセージにアクセストークンを含めない。
 */
@Tag("small")
@DisplayName("ES-04 デプロイ依頼クライアントのテスト（UC-AD-007 デプロイを実行する）")
class DeployPipelineClientTest {

  private static final String BASE_URL = "http://ci-cd.example.com";
  private static final String DEPLOY_URL = BASE_URL + "/deployments";
  private static final String TOKEN = "ci-secret-token-780";
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final String ENVIRONMENT = "ステージング";
  private static final String DEPLOY_VERSION = "1.2.0";
  private static final String ROLLBACK_PROCEDURE = "1.1.0 のイメージを再デプロイする";

  private RestClient.Builder builder;
  private MockRestServiceServer server;

  @BeforeEach
  void setUp() {
    builder = RestClient.builder().baseUrl(BASE_URL);
    server = MockRestServiceServer.bindTo(builder).build();
  }

  private DeployPipelineClient client(@Nullable String accessToken) {
    return new DeployPipelineClient(builder.build(), accessToken);
  }

  private DeployPipelineResult deploy(@Nullable String accessToken) {
    return client(accessToken)
        .deploy(RELEASE_PLAN_ID, ENVIRONMENT, DEPLOY_VERSION, ROLLBACK_PROCEDURE);
  }

  private void respondWith(String json) {
    server.expect(requestTo(DEPLOY_URL)).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
  }

  @Test
  @DisplayName("デプロイを依頼したとき、POST /deployments に計画ID（文字列）・環境・バージョン・ロールバック手順をJSONで送る（基本フロー4）")
  void shouldPostDeployRequest() {
    server
        .expect(requestTo(DEPLOY_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.releasePlanId").value("9001"))
        .andExpect(jsonPath("$.environment").value(ENVIRONMENT))
        .andExpect(jsonPath("$.version").value(DEPLOY_VERSION))
        .andExpect(jsonPath("$.rollbackProcedure").value(ROLLBACK_PROCEDURE))
        .andRespond(withSuccess("{\"status\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));

    deploy(TOKEN);

    server.verify();
  }

  @Test
  @DisplayName("ES-04 が成功を返したとき、状態SUCCESS・エラーメッセージなしの結果を返す（基本フロー5）")
  void shouldReturnSuccess() {
    respondWith("{\"status\":\"SUCCESS\"}");

    DeployPipelineResult result = deploy(TOKEN);

    server.verify();
    assertThat(result.status()).isEqualTo(DeployResultStatus.SUCCESS);
    assertThat(result.errorMessage()).isNull();
  }

  @Test
  @DisplayName("ES-04 が失敗とエラーメッセージを返したとき、状態FAILEDとエラーメッセージをそのまま返す")
  void shouldReturnFailedWithErrorMessage() {
    respondWith("{\"status\":\"FAILED\",\"errorMessage\":\"ヘルスチェックがタイムアウトした\"}");

    DeployPipelineResult result = deploy(TOKEN);

    assertThat(result.status()).isEqualTo(DeployResultStatus.FAILED);
    assertThat(result.errorMessage()).isEqualTo("ヘルスチェックがタイムアウトした");
  }

  @Test
  @DisplayName("ES-04 がロールバック・デプロイ中を返したとき、それぞれ対応する状態を返す")
  void shouldReturnRollbackAndDeploying() {
    respondWith("{\"status\":\"ROLLBACK\",\"errorMessage\":\"起動に失敗したため切り戻した\"}");
    DeployPipelineResult rollback = deploy(TOKEN);
    server.verify();
    server.reset();
    respondWith("{\"status\":\"DEPLOYING\"}");
    DeployPipelineResult deploying = deploy(TOKEN);

    assertThat(rollback.status()).isEqualTo(DeployResultStatus.ROLLBACK);
    assertThat(rollback.errorMessage()).isEqualTo("起動に失敗したため切り戻した");
    assertThat(deploying.status()).isEqualTo(DeployResultStatus.DEPLOYING);
    assertThat(deploying.errorMessage()).isNull();
  }

  @Test
  @DisplayName("ES-04 のエラーメッセージが空白だけのとき、未設定（null）として返す")
  void shouldNormalizeBlankErrorMessage() {
    respondWith("{\"status\":\"FAILED\",\"errorMessage\":\"   \"}");

    assertThat(deploy(TOKEN).errorMessage()).isNull();
  }

  @Test
  @DisplayName("ES-04 のエラーメッセージが最大文字数を超えるとき、最大文字数に切り詰めて返す（記録できる長さにそろえる）")
  void shouldTruncateLongErrorMessage() {
    String longMessage = "え".repeat(DeployResult.ERROR_MESSAGE_MAX_LENGTH + 10);
    respondWith("{\"status\":\"FAILED\",\"errorMessage\":\"" + longMessage + "\"}");

    String errorMessage = deploy(TOKEN).errorMessage();

    assertThat(errorMessage).isEqualTo("え".repeat(DeployResult.ERROR_MESSAGE_MAX_LENGTH));
  }

  @Test
  @DisplayName("アクセストークンが設定されているとき、Bearer 認証ヘッダーを送る（制約2 ES-04 への接続権限）")
  void shouldSendBearerTokenWhenConfigured() {
    server
        .expect(requestTo(DEPLOY_URL))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
        .andRespond(withSuccess("{\"status\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));

    deploy(TOKEN);

    server.verify();
  }

  @Test
  @DisplayName("アクセストークンが未設定（null）・空白のとき、認証ヘッダーを送らない")
  void shouldNotSendAuthorizationWithoutToken() {
    server
        .expect(requestTo(DEPLOY_URL))
        .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
        .andRespond(withSuccess("{\"status\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));
    deploy(null);
    server.verify();
    server.reset();
    server
        .expect(requestTo(DEPLOY_URL))
        .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
        .andRespond(withSuccess("{\"status\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));

    deploy(" ");

    server.verify();
  }

  @Test
  @DisplayName("ES-04 が500を返したとき、DeployPipelineExceptionを投げ、メッセージにトークンを含めない（代替フロー4a）")
  void shouldThrowOnServerError() {
    server.expect(requestTo(DEPLOY_URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

    assertThatThrownBy(() -> deploy(TOKEN))
        .isInstanceOf(DeployPipelineException.class)
        .hasMessageNotContaining(TOKEN);
    server.verify();
  }

  @Test
  @DisplayName("ES-04 が401を返したとき（接続権限なし）、DeployPipelineExceptionを投げる")
  void shouldThrowOnClientError() {
    server.expect(requestTo(DEPLOY_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

    assertThatThrownBy(() -> deploy(TOKEN))
        .isInstanceOf(DeployPipelineException.class)
        .hasMessageNotContaining(TOKEN);
  }

  @Test
  @DisplayName("ES-04 に接続できないとき、DeployPipelineExceptionを投げ、メッセージにトークンを含めない（代替フロー4a）")
  void shouldThrowOnConnectionFailure() {
    server
        .expect(requestTo(DEPLOY_URL))
        .andRespond(withException(new ConnectException("Connection refused")));

    assertThatThrownBy(() -> deploy(TOKEN))
        .isInstanceOf(DeployPipelineException.class)
        .hasMessageNotContaining(TOKEN);
  }

  @Test
  @DisplayName("ES-04 の応答に本文がないとき、DeployPipelineExceptionを投げる")
  void shouldThrowWhenBodyEmpty() {
    server.expect(requestTo(DEPLOY_URL)).andRespond(withSuccess());

    assertThatThrownBy(() -> deploy(TOKEN)).isInstanceOf(DeployPipelineException.class);
  }

  @Test
  @DisplayName("ES-04 の応答に status がないとき、DeployPipelineExceptionを投げる")
  void shouldThrowWhenStatusMissing() {
    respondWith("{\"errorMessage\":\"unknown\"}");

    assertThatThrownBy(() -> deploy(TOKEN)).isInstanceOf(DeployPipelineException.class);
  }

  @Test
  @DisplayName("ES-04 の応答の status が定義外の値（日本語ラベルを含む）のとき、DeployPipelineExceptionを投げる")
  void shouldThrowWhenStatusUndefined() {
    respondWith("{\"status\":\"CANCELLED\"}");
    assertThatThrownBy(() -> deploy(TOKEN)).isInstanceOf(DeployPipelineException.class);
    server.reset();
    respondWith("{\"status\":\"成功\"}");

    assertThatThrownBy(() -> deploy(TOKEN)).isInstanceOf(DeployPipelineException.class);
  }

  @Test
  @DisplayName("DeployPipelineExceptionは、400・409に変換される例外型を継承しない")
  void exceptionShouldNotBeArgumentOrStateException() {
    DeployPipelineException exception =
        new DeployPipelineException("ES-04 error", new IOException());

    assertThat(exception)
        .isInstanceOf(RuntimeException.class)
        .isNotInstanceOf(IllegalArgumentException.class)
        .isNotInstanceOf(IllegalStateException.class);
  }
}
