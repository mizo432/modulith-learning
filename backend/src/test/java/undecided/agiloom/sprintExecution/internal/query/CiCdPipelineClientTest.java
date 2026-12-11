package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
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
import undecided.agiloom.sprintExecution.spi.PipelineStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("CI/CD パイプラインクライアントのテスト（UC-SP-019 ビルド・デプロイ状況を確認する、#1076）")
class CiCdPipelineClientTest {

  private static final String BASE_URL = "http://ci-cd.example.com";
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(6001L);
  private static final String STATUS_URL =
      BASE_URL + "/sprint-backlog-items/6001/build-deploy-status";
  private static final String TOKEN = "ci-secret-token-1076";

  private RestClient.Builder builder;
  private MockRestServiceServer server;

  @BeforeEach
  void setUp() {
    builder = RestClient.builder().baseUrl(BASE_URL);
    server = MockRestServiceServer.bindTo(builder).build();
  }

  private CiCdPipelineClient client(@Nullable String accessToken) {
    return new CiCdPipelineClient(builder.build(), accessToken);
  }

  @Test
  @DisplayName("ES-04 がビルドとデプロイの状況を返したとき、クライアントは4項目をそのまま変換する")
  void shouldConvertBuildAndDeployStatus() {
    server
        .expect(requestTo(STATUS_URL))
        .andExpect(method(HttpMethod.GET))
        .andRespond(
            withSuccess(
                "{\"buildStatus\":\"FAILURE\",\"buildUrl\":\"https://ci.example.com/builds/42\","
                    + "\"deployStatus\":\"RUNNING\",\"deployUrl\":\"https://ci.example.com/deploys/7\"}",
                MediaType.APPLICATION_JSON));

    BuildDeployStatus status = client(TOKEN).fetch(ITEM_ID);

    server.verify();
    assertThat(status.buildStatus()).isEqualTo(PipelineStatus.FAILURE);
    assertThat(status.buildUrl()).isEqualTo("https://ci.example.com/builds/42");
    assertThat(status.deployStatus()).isEqualTo(PipelineStatus.RUNNING);
    assertThat(status.deployUrl()).isEqualTo("https://ci.example.com/deploys/7");
  }

  @Test
  @DisplayName("ES-04 の応答にデプロイ状況と URL がないとき、クライアントはそれらを null として返す")
  void shouldReturnNullDeployWhenAbsent() {
    server
        .expect(requestTo(STATUS_URL))
        .andRespond(withSuccess("{\"buildStatus\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));

    BuildDeployStatus status = client(TOKEN).fetch(ITEM_ID);

    server.verify();
    assertThat(status.buildStatus()).isEqualTo(PipelineStatus.SUCCESS);
    assertThat(status.buildUrl()).isNull();
    assertThat(status.deployStatus()).isNull();
    assertThat(status.deployUrl()).isNull();
  }

  @Test
  @DisplayName("ES-04 の応答のデプロイ状況が null のとき、クライアントは null として返す")
  void shouldReturnNullDeployWhenExplicitNull() {
    server
        .expect(requestTo(STATUS_URL))
        .andRespond(
            withSuccess(
                "{\"buildStatus\":\"RUNNING\",\"buildUrl\":null,\"deployStatus\":null,\"deployUrl\":null}",
                MediaType.APPLICATION_JSON));

    BuildDeployStatus status = client(TOKEN).fetch(ITEM_ID);

    server.verify();
    assertThat(status.buildStatus()).isEqualTo(PipelineStatus.RUNNING);
    assertThat(status.deployStatus()).isNull();
  }

  @Test
  @DisplayName("アクセストークンが設定されているとき、クライアントは Bearer 認証ヘッダーを送る（UC 制約2）")
  void shouldSendBearerTokenWhenConfigured() {
    server
        .expect(requestTo(STATUS_URL))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
        .andRespond(withSuccess("{\"buildStatus\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));

    client(TOKEN).fetch(ITEM_ID);

    server.verify();
  }

  @Test
  @DisplayName("アクセストークンが未設定（null）のとき、クライアントは認証ヘッダーを送らない")
  void shouldNotSendAuthorizationWhenTokenIsNull() {
    server
        .expect(requestTo(STATUS_URL))
        .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
        .andRespond(withSuccess("{\"buildStatus\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));

    client(null).fetch(ITEM_ID);

    server.verify();
  }

  @Test
  @DisplayName("アクセストークンが空白のとき、クライアントは認証ヘッダーを送らない")
  void shouldNotSendAuthorizationWhenTokenIsBlank() {
    server
        .expect(requestTo(STATUS_URL))
        .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
        .andRespond(withSuccess("{\"buildStatus\":\"SUCCESS\"}", MediaType.APPLICATION_JSON));

    client(" ").fetch(ITEM_ID);

    server.verify();
  }

  @Test
  @DisplayName("ES-04 が500を返したとき、クライアントは CI/CD 連携例外を投げ、メッセージにトークンを含めない（代替フロー4a）")
  void shouldThrowOnServerError() {
    server
        .expect(requestTo(STATUS_URL))
        .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

    assertThatThrownBy(() -> client(TOKEN).fetch(ITEM_ID))
        .isInstanceOf(CiCdPipelineException.class)
        .hasMessageNotContaining(TOKEN);
    server.verify();
  }

  @Test
  @DisplayName("ES-04 が404を返したとき、クライアントは CI/CD 連携例外を投げる")
  void shouldThrowOnClientError() {
    server.expect(requestTo(STATUS_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));

    assertThatThrownBy(() -> client(TOKEN).fetch(ITEM_ID))
        .isInstanceOf(CiCdPipelineException.class);
    server.verify();
  }

  @Test
  @DisplayName("ES-04 に接続できないとき、クライアントは CI/CD 連携例外を投げる（代替フロー4a）")
  void shouldThrowOnConnectionFailure() {
    server
        .expect(requestTo(STATUS_URL))
        .andRespond(withException(new ConnectException("Connection refused")));

    assertThatThrownBy(() -> client(TOKEN).fetch(ITEM_ID))
        .isInstanceOf(CiCdPipelineException.class)
        .hasMessageNotContaining(TOKEN);
  }

  @Test
  @DisplayName("ES-04 の応答に buildStatus がないとき、クライアントは CI/CD 連携例外を投げる")
  void shouldThrowWhenBuildStatusMissing() {
    server
        .expect(requestTo(STATUS_URL))
        .andRespond(
            withSuccess(
                "{\"buildUrl\":\"https://ci.example.com/builds/42\"}", MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> client(TOKEN).fetch(ITEM_ID))
        .isInstanceOf(CiCdPipelineException.class);
  }

  @Test
  @DisplayName("ES-04 の応答のビルド状況が定義外の値のとき、クライアントは CI/CD 連携例外を投げる")
  void shouldThrowWhenBuildStatusUnknown() {
    server
        .expect(requestTo(STATUS_URL))
        .andRespond(withSuccess("{\"buildStatus\":\"CANCELLED\"}", MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> client(TOKEN).fetch(ITEM_ID))
        .isInstanceOf(CiCdPipelineException.class);
  }

  @Test
  @DisplayName("ES-04 の応答のデプロイ状況が定義外の値のとき、クライアントは CI/CD 連携例外を投げる")
  void shouldThrowWhenDeployStatusUnknown() {
    server
        .expect(requestTo(STATUS_URL))
        .andRespond(
            withSuccess(
                "{\"buildStatus\":\"SUCCESS\",\"deployStatus\":\"成功\"}",
                MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> client(TOKEN).fetch(ITEM_ID))
        .isInstanceOf(CiCdPipelineException.class);
  }

  @Test
  @DisplayName("ES-04 の応答に本文がないとき、クライアントは CI/CD 連携例外を投げる")
  void shouldThrowWhenBodyEmpty() {
    server.expect(requestTo(STATUS_URL)).andRespond(withSuccess());

    assertThatThrownBy(() -> client(TOKEN).fetch(ITEM_ID))
        .isInstanceOf(CiCdPipelineException.class);
  }

  @Test
  @DisplayName("CI/CD 連携例外は 400・409 に変換される例外型を継承しない")
  void exceptionShouldNotBeArgumentOrStateException() {
    CiCdPipelineException exception = new CiCdPipelineException("ES-04 error", new IOException());

    assertThat(exception)
        .isInstanceOf(RuntimeException.class)
        .isNotInstanceOf(IllegalArgumentException.class)
        .isNotInstanceOf(IllegalStateException.class);
  }
}
