package undecided.generic.accountMgmt.internal.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Issue #1252: backend から認可サーバーの内部向け API を呼ぶ RestClient が、client credentials で取得した
 * サービス間トークンを付けることのテスト。
 *
 * <p>認可サーバーの代わりにローカルの HTTP サーバーを立て、トークンエンドポイント（/oauth2/token）と内部向け API
 * （/api/auth/users/**）の両方を受ける。UserCommandImpl／UserQueryImpl はこの RestClient Bean だけを使うため、Bean
 * が付けるヘッダーを確認すれば 3 つの呼び出し（GET first-login、POST first-login-password、POST password）を確認できる。
 */
@Tag("small")
@DisplayName("AccountManagementConfigのRestClientはサービス間トークンを付ける（Issue #1252）")
class AccountManagementConfigTest {

  private static final String CLIENT_ID = "backend";
  private static final String CLIENT_SECRET = "test-internal-client-secret";
  private static final String SCOPE = "auth.internal";
  private static final String ISSUED_TOKEN = "issued-internal-access-token";

  private HttpServer server;
  private final List<RecordedRequest> tokenRequests = new CopyOnWriteArrayList<>();
  private final List<RecordedRequest> apiRequests = new CopyOnWriteArrayList<>();

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/oauth2/token",
        exchange -> {
          tokenRequests.add(RecordedRequest.of(exchange));
          respond(
              exchange,
              200,
              "{\"access_token\":\""
                  + ISSUED_TOKEN
                  + "\",\"token_type\":\"Bearer\",\"expires_in\":900,\"scope\":\""
                  + SCOPE
                  + "\"}");
        });
    server.createContext(
        "/api/auth/users",
        exchange -> {
          apiRequests.add(RecordedRequest.of(exchange));
          if (exchange.getRequestMethod().equals("GET")) {
            respond(exchange, 200, "{\"username\":\"testuser\",\"isFirstLogin\":true}");
          } else {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
          }
        });
    server.start();
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  private String baseUrl() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  private ApplicationContextRunner contextRunner() {
    return new ApplicationContextRunner()
        .withUserConfiguration(AccountManagementConfig.class)
        .withPropertyValues(
            "account-management.authorization-client.token-uri=" + baseUrl() + "/oauth2/token",
            "account-management.authorization-client.client-id=" + CLIENT_ID,
            "account-management.authorization-client.client-secret=" + CLIENT_SECRET,
            "account-management.authorization-client.scope=" + SCOPE);
  }

  @Test
  @DisplayName("GET first-login に Bearer トークンが付く")
  void shouldAttachBearerTokenToFirstLoginStatusRequest() {
    contextRunner()
        .run(
            context -> {
              RestClient restClient = context.getBean("accountManagementRestClient", RestClient.class);

              restClient
                  .get()
                  .uri(baseUrl() + "/api/auth/users/testuser/first-login")
                  .retrieve()
                  .toBodilessEntity();

              assertThat(apiRequests).hasSize(1);
              assertThat(apiRequests.getFirst().authorization())
                  .as("トークンエンドポイントで取得したトークンが Bearer で付くこと")
                  .isEqualTo("Bearer " + ISSUED_TOKEN);
            });
  }

  @Test
  @DisplayName("POST first-login-password と POST password に Bearer トークンが付く")
  void shouldAttachBearerTokenToPasswordRequests() {
    contextRunner()
        .run(
            context -> {
              RestClient restClient = context.getBean("accountManagementRestClient", RestClient.class);

              restClient
                  .post()
                  .uri(baseUrl() + "/api/auth/users/testuser/first-login-password")
                  .contentType(MediaType.APPLICATION_JSON)
                  .body("{\"currentPassword\":null,\"newPassword\":\"newPassword123\"}")
                  .retrieve()
                  .toBodilessEntity();
              restClient
                  .post()
                  .uri(baseUrl() + "/api/auth/users/testuser/password")
                  .contentType(MediaType.APPLICATION_JSON)
                  .body("{\"currentPassword\":\"current\",\"newPassword\":\"newPassword123\"}")
                  .retrieve()
                  .toBodilessEntity();

              assertThat(apiRequests).hasSize(2);
              assertThat(apiRequests)
                  .extracting(RecordedRequest::path)
                  .containsExactly(
                      "/api/auth/users/testuser/first-login-password",
                      "/api/auth/users/testuser/password");
              assertThat(apiRequests)
                  .extracting(RecordedRequest::authorization)
                  .as("どちらの POST にも Bearer トークンが付くこと")
                  .containsOnly("Bearer " + ISSUED_TOKEN);
            });
  }

  @Test
  @DisplayName("トークンは client credentials・専用スコープ・Basic 認証で取得する")
  void shouldObtainTokenByClientCredentials() {
    contextRunner()
        .run(
            context -> {
              RestClient restClient = context.getBean("accountManagementRestClient", RestClient.class);

              restClient
                  .get()
                  .uri(baseUrl() + "/api/auth/users/testuser/first-login")
                  .retrieve()
                  .toBodilessEntity();

              assertThat(tokenRequests).as("トークンエンドポイントが呼ばれること").isNotEmpty();
              RecordedRequest tokenRequest = tokenRequests.getFirst();
              assertThat(tokenRequest.method()).isEqualTo("POST");
              Map<String, String> form = tokenRequest.form();
              assertThat(form).containsEntry("grant_type", "client_credentials");
              assertThat(Arrays.asList(form.getOrDefault("scope", "").split(" ")))
                  .as("専用スコープを要求すること")
                  .contains(SCOPE);
              String expectedBasic =
                  "Basic "
                      + Base64.getEncoder()
                          .encodeToString(
                              (CLIENT_ID + ":" + CLIENT_SECRET).getBytes(StandardCharsets.UTF_8));
              assertThat(tokenRequest.authorization())
                  .as("設定したクライアント資格情報で Basic 認証すること")
                  .isEqualTo(expectedBasic);
            });
  }

  private static void respond(HttpExchange exchange, int status, String json) throws IOException {
    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    try (var body = exchange.getResponseBody()) {
      body.write(bytes);
    }
  }

  /** ローカル HTTP サーバーが受けたリクエストの記録。 */
  private record RecordedRequest(String method, String path, String authorization, String body) {

    static RecordedRequest of(HttpExchange exchange) throws IOException {
      String body =
          new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      String authorization = exchange.getRequestHeaders().getFirst("Authorization");
      return new RecordedRequest(
          exchange.getRequestMethod(),
          exchange.getRequestURI().getPath(),
          authorization == null ? "" : authorization,
          body);
    }

    Map<String, String> form() {
      return Arrays.stream(body.split("&"))
          .filter(pair -> !pair.isEmpty())
          .map(pair -> pair.split("=", 2))
          .collect(
              Collectors.toMap(
                  kv -> URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                  kv -> kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : ""));
    }
  }
}
