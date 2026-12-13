package undecided.authorization.infra.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.nimbusds.jose.util.JSONObjectUtils;
import jakarta.servlet.Filter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import undecided.authorization.domain.model.user.User;
import undecided.authorization.domain.model.user.UserRepository;
import undecided.authorization.domain.model.user.UserType;

/**
 * Issue #1252: 認可サーバーの内部向け API（/api/auth/users/** と check 系）のアクセス制御テスト。
 *
 * <p>受入条件:
 *
 * <ul>
 *   <li>未認証で /api/auth/users/** と check 系を呼ぶと 401／403 になる
 *   <li>認可サーバー自身が client credentials で発行した、専用スコープ auth.internal 付きトークンでは呼べる
 *   <li>/api/auth/login、/login、OAuth2 標準エンドポイントは従来どおり使える
 * </ul>
 *
 * <p>本番の SecurityFilterChain をそのまま通すため、springSecurityFilterChain を MockMvc に追加する。 既存チェーンは
 * redirectToHttps を使うため、全リクエストを https スキームで送る。
 */
@Tag("medium")
@DisplayName("内部向けAPIのサービス間認証（Issue #1252）")
@SpringBootTest(
    properties = {
      "OAUTH2_INTERNAL_CLIENT_ID=" + InternalApiSecurityTest.INTERNAL_CLIENT_ID,
      "OAUTH2_INTERNAL_CLIENT_SECRET=" + InternalApiSecurityTest.INTERNAL_CLIENT_SECRET,
      "AUTH_ADMIN_INITIAL_PASSWORD=" + InternalApiSecurityTest.ADMIN_INITIAL_PASSWORD
    })
@ActiveProfiles("test")
@Import(InternalApiSecurityTest.TestcontainersConfig.class)
class InternalApiSecurityTest {

  static final String INTERNAL_CLIENT_ID = "backend";
  static final String INTERNAL_CLIENT_SECRET = "test-internal-client-secret";
  static final String ADMIN_INITIAL_PASSWORD = "test-admin-initial-password";
  static final String INTERNAL_SCOPE = "auth.internal";

  private static final AtomicInteger USER_SEQUENCE = new AtomicInteger();

  @TestConfiguration
  static class TestcontainersConfig {
    @Bean
    @ServiceConnection(name = "postgresql")
    public PostgreSQLContainer<?> postgresContainer() {
      return new PostgreSQLContainer<>("postgres:17.0");
    }
  }

  @Autowired private WebApplicationContext context;

  @Autowired
  @Qualifier("springSecurityFilterChain")
  private Filter springSecurityFilterChain;

  @Autowired private UserRepository userRepository;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JwtEncoder jwtEncoder;

  private MockMvc mockMvc;

  @BeforeEach
  void setUpMockMvc() {
    mockMvc =
        MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();
  }

  /** 内部向け API の全エンドポイント（メソッド・パス・本文）。username は呼び出し時に差し込む。 */
  static Stream<InternalEndpoint> internalEndpoints() {
    return Stream.of(
        new InternalEndpoint("GET first-login", u -> get("/api/auth/users/{u}/first-login", u)),
        new InternalEndpoint(
            "POST password",
            u ->
                post("/api/auth/users/{u}/password", u)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"currentPassword\":\"whatever\",\"newPassword\":\"attackerPass123\"}")),
        new InternalEndpoint(
            "POST first-login-password",
            u ->
                post("/api/auth/users/{u}/first-login-password", u)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"currentPassword\":null,\"newPassword\":\"attackerPass123\"}")),
        new InternalEndpoint(
            "GET check-role",
            u -> get("/api/auth/check-role").param("username", u).param("roleName", "ROLE_USER")),
        new InternalEndpoint(
            "GET check-permission",
            u ->
                get("/api/auth/check-permission")
                    .param("username", u)
                    .param("permissionName", "user:read")),
        new InternalEndpoint(
            "GET is-authorized",
            u ->
                get("/api/auth/is-authorized")
                    .param("username", u)
                    .param("resource", "user")
                    .param("action", "read")));
  }

  @Nested
  @DisplayName("未認証の呼び出し")
  class Unauthenticated {

    @ParameterizedTest(name = "{0} はトークンなしで 401／403 になる")
    @MethodSource(
        "undecided.authorization.infra.config.InternalApiSecurityTest#internalEndpoints")
    @DisplayName("内部向けAPIはトークンなしでは拒否される")
    void shouldRejectWithoutToken(InternalEndpoint endpoint) throws Exception {
      // Given: 初回ログイン状態（空パスワード）のユーザー
      User victim = saveFirstLoginUser();

      // When
      int status = perform(endpoint.request(victim.getUsername())).getResponse().getStatus();

      // Then
      assertThat(status).as("%s は未認証で拒否されること", endpoint).isIn(401, 403);
    }

    @Test
    @DisplayName("未認証の first-login-password は拒否され、パスワードもfirstLoginも変わらない")
    void shouldNotChangeFirstLoginUserPasswordWithoutToken() throws Exception {
      // Given: 空パスワード＋firstLogin=true のユーザー（Issue で乗っ取り対象とされた状態）
      User victim = saveFirstLoginUser();

      // When: 攻撃者が未認証でパスワードを設定しようとする
      int status =
          perform(
                  post("/api/auth/users/{u}/first-login-password", victim.getUsername())
                      .contentType(MediaType.APPLICATION_JSON)
                      .content("{\"currentPassword\":null,\"newPassword\":\"attackerPass123\"}"))
              .getResponse()
              .getStatus();

      // Then
      assertThat(status).as("未認証で拒否されること").isIn(401, 403);
      User reloaded = userRepository.findByUsername(victim.getUsername()).orElseThrow();
      assertThat(reloaded.getPassword()).as("パスワードが設定されていないこと").isEmpty();
      assertThat(passwordEncoder.matches("attackerPass123", reloaded.getPassword()))
          .as("攻撃者のパスワードでログインできないこと")
          .isFalse();
      assertThat(reloaded.isFirstLogin()).as("firstLogin が true のまま残ること").isTrue();
    }

    @Test
    @DisplayName("署名が不正なトークンでは拒否される")
    void shouldRejectInvalidToken() throws Exception {
      User victim = saveFirstLoginUser();

      int status =
          perform(
                  get("/api/auth/users/{u}/first-login", victim.getUsername())
                      .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt"))
              .getResponse()
              .getStatus();

      assertThat(status).as("不正なトークンは認証されないこと").isEqualTo(401);
    }
  }

  @Nested
  @DisplayName("専用スコープを持たないトークン")
  class WithoutInternalScope {

    @ParameterizedTest(name = "{0} は auth.internal スコープなしのトークンで 403 になる")
    @MethodSource(
        "undecided.authorization.infra.config.InternalApiSecurityTest#internalEndpoints")
    @DisplayName("認可サーバーが署名した有効なJWTでも、auth.internal スコープがなければ拒否される")
    void shouldRejectTokenWithoutInternalScope(InternalEndpoint endpoint) throws Exception {
      // Given: 自分の鍵で署名した有効な JWT。スコープは frontend 相当（openid profile）で auth.internal を含まない
      User victim = saveFirstLoginUser();
      String token = encodeToken("frontend", List.of("openid", "profile"));

      // When
      int status =
          perform(
                  endpoint
                      .request(victim.getUsername())
                      .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
              .getResponse()
              .getStatus();

      // Then
      assertThat(status).as("%s はスコープ不足で拒否されること", endpoint).isEqualTo(403);
    }
  }

  @Nested
  @DisplayName("正規のサービス間呼び出し（client credentials）")
  class WithInternalClientToken {

    @Test
    @DisplayName("内部クライアントは client credentials で auth.internal スコープのトークンを取得できる")
    void shouldIssueInternalTokenByClientCredentials() throws Exception {
      MvcResult result = requestClientCredentialsToken(INTERNAL_CLIENT_ID, INTERNAL_CLIENT_SECRET);

      assertThat(result.getResponse().getStatus()).as("トークンを取得できること").isEqualTo(200);
      Map<String, Object> body = JSONObjectUtils.parse(result.getResponse().getContentAsString());
      assertThat(body.get("access_token")).as("アクセストークンが返ること").isNotNull();
      assertThat(String.valueOf(body.get("scope")).split(" "))
          .as("auth.internal スコープが付与されること")
          .contains(INTERNAL_SCOPE);
      assertThat(((Number) body.get("expires_in")).longValue())
          .as("アクセストークンの有効期間は15分以内であること")
          .isPositive()
          .isLessThanOrEqualTo(Duration.ofMinutes(15).toSeconds());
    }

    @Test
    @DisplayName("誤ったシークレットではトークンを取得できない")
    void shouldNotIssueTokenWithWrongSecret() throws Exception {
      MvcResult result = requestClientCredentialsToken(INTERNAL_CLIENT_ID, "wrong-secret");

      assertThat(result.getResponse().getStatus()).as("クライアント認証に失敗すること").isEqualTo(401);
    }

    @Test
    @DisplayName("取得したトークンで first-login 状態を取得できる")
    void shouldGetFirstLoginStatusWithInternalToken() throws Exception {
      User user = saveFirstLoginUser();
      String token = obtainInternalToken();

      MvcResult result =
          perform(
              get("/api/auth/users/{u}/first-login", user.getUsername())
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      Map<String, Object> body = JSONObjectUtils.parse(result.getResponse().getContentAsString());
      assertThat(body).containsEntry("username", user.getUsername());
      assertThat(body).containsEntry("isFirstLogin", true);
    }

    @Test
    @DisplayName("取得したトークンで初回パスワードを設定できる")
    void shouldSetFirstLoginPasswordWithInternalToken() throws Exception {
      User user = saveFirstLoginUser();
      String token = obtainInternalToken();

      int status =
          perform(
                  post("/api/auth/users/{u}/first-login-password", user.getUsername())
                      .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                      .contentType(MediaType.APPLICATION_JSON)
                      .content("{\"currentPassword\":null,\"newPassword\":\"newPassword123\"}"))
              .getResponse()
              .getStatus();

      assertThat(status).isEqualTo(204);
      User reloaded = userRepository.findByUsername(user.getUsername()).orElseThrow();
      assertThat(passwordEncoder.matches("newPassword123", reloaded.getPassword()))
          .as("新しいパスワードが設定されること")
          .isTrue();
      assertThat(reloaded.isFirstLogin()).as("firstLogin が解除されること").isFalse();
    }

    @Test
    @DisplayName("取得したトークンで通常のパスワード変更ができる")
    void shouldChangePasswordWithInternalToken() throws Exception {
      User user = saveUserWithPassword("currentPassword123");
      String token = obtainInternalToken();

      int status =
          perform(
                  post("/api/auth/users/{u}/password", user.getUsername())
                      .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                      .contentType(MediaType.APPLICATION_JSON)
                      .content(
                          "{\"currentPassword\":\"currentPassword123\","
                              + "\"newPassword\":\"newPassword123\"}"))
              .getResponse()
              .getStatus();

      assertThat(status).isEqualTo(204);
      User reloaded = userRepository.findByUsername(user.getUsername()).orElseThrow();
      assertThat(passwordEncoder.matches("newPassword123", reloaded.getPassword()))
          .as("新しいパスワードに変わること")
          .isTrue();
    }

    @ParameterizedTest(name = "{0} を取得したトークンで呼べる")
    @MethodSource("undecided.authorization.infra.config.InternalApiSecurityTest#checkEndpoints")
    @DisplayName("取得したトークンで check 系を呼べる")
    void shouldCallCheckEndpointsWithInternalToken(InternalEndpoint endpoint) throws Exception {
      String token = obtainInternalToken();

      int status =
          perform(
                  endpoint
                      .request("partner_employee")
                      .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
              .getResponse()
              .getStatus();

      assertThat(status).as("%s を呼べること", endpoint).isEqualTo(200);
    }
  }

  @Nested
  @DisplayName("公開エンドポイントと OAuth2 フローの維持")
  class PublicEndpoints {

    @Test
    @DisplayName("/api/auth/login は未認証で呼べる")
    void shouldAllowLoginWithoutToken() throws Exception {
      MvcResult result =
          perform(
              post("/api/auth/login")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"username\":\"partner_employee\",\"password\":\"password\"}"));

      assertThat(result.getResponse().getStatus()).as("ログインに成功すること").isEqualTo(200);
      Map<String, Object> body = JSONObjectUtils.parse(result.getResponse().getContentAsString());
      assertThat(body).containsEntry("username", "partner_employee");
    }

    @Test
    @DisplayName("/oauth2/jwks は未認証で取得できる")
    void shouldServeJwks() throws Exception {
      MvcResult result = perform(get("/oauth2/jwks"));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(JSONObjectUtils.parse(result.getResponse().getContentAsString()))
          .containsKey("keys");
    }

    @Test
    @DisplayName("/oauth2/authorize は認可サーバーのエンドポイントが処理し、401／403 にならない")
    void shouldLeaveAuthorizeEndpointToAuthorizationServer() throws Exception {
      // 注: 現行の Order(1) チェーンには authenticated() の指定がないため、未認証の認可要求は /login ではなく
      // redirect_uri へ invalid_request で戻る（変更前からの挙動で Issue #1252 の対象外）。ここでは、認可サーバーの
      // エンドポイントが OAuth2 のリダイレクト応答を返すこと（新しいチェーンに拾われないこと）だけを確認する。
      MvcResult result =
          perform(
              // 認可エンドポイントはクエリ文字列からパラメーターを読むため、URI に直接含める
              get("/oauth2/authorize?response_type=code&client_id=frontend&scope=openid"
                      + "&redirect_uri=https://localhost:3000/callback"
                      + "&code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
                      + "&code_challenge_method=S256")
                  .accept(MediaType.TEXT_HTML));

      assertThat(result.getResponse().getStatus())
          .as("認可エンドポイントがリダイレクト応答を返すこと: %s", result.getResponse().getErrorMessage())
          .isEqualTo(302);
      assertThat(result.getResponse().getRedirectedUrl())
          .as("登録済みクライアントの redirect_uri へ戻ること")
          .startsWith("https://localhost:3000/callback");
    }

    @Test
    @DisplayName("/login は未認証で拒否されない")
    void shouldNotRejectLoginPage() throws Exception {
      int status = perform(get("/login").accept(MediaType.TEXT_HTML)).getResponse().getStatus();

      assertThat(status).as("/login が認可で拒否されないこと").isNotIn(401, 403);
      assertThat(status).as("/login が別のログインへ転送されないこと").isNotEqualTo(302);
    }
  }

  static Stream<InternalEndpoint> checkEndpoints() {
    return internalEndpoints().filter(e -> e.name().startsWith("GET check-") || e.name().startsWith("GET is-"));
  }

  /**
   * HTTPS のリクエストとして実行する。redirectToHttps はスキームで判定するため、secure フラグだけでなくスキームとポートも
   * https にする。
   */
  private MvcResult perform(MockHttpServletRequestBuilder request) throws Exception {
    return mockMvc
        .perform(
            request
                .secure(true)
                .with(
                    req -> {
                      req.setScheme("https");
                      req.setServerPort(443);
                      return req;
                    }))
        .andReturn();
  }

  private MvcResult requestClientCredentialsToken(String clientId, String clientSecret)
      throws Exception {
    String basic =
        Base64.getEncoder()
            .encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
    return perform(
        post("/oauth2/token")
            .header(HttpHeaders.AUTHORIZATION, "Basic " + basic)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .param("grant_type", "client_credentials")
            .param("scope", INTERNAL_SCOPE));
  }

  private String obtainInternalToken() throws Exception {
    MvcResult result = requestClientCredentialsToken(INTERNAL_CLIENT_ID, INTERNAL_CLIENT_SECRET);
    assertThat(result.getResponse().getStatus())
        .as("前提: 内部クライアントのトークンを取得できること")
        .isEqualTo(200);
    return (String)
        JSONObjectUtils.parse(result.getResponse().getContentAsString()).get("access_token");
  }

  private String encodeToken(String subject, List<String> scopes) {
    Instant now = Instant.now();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer("https://localhost:8443")
            .subject(subject)
            .issuedAt(now)
            .expiresAt(now.plus(Duration.ofMinutes(5)))
            .claim("scope", String.join(" ", scopes))
            .claim("authorities", List.of("ROLE_ADMIN"))
            .build();
    return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
  }

  private User saveFirstLoginUser() {
    int n = USER_SEQUENCE.incrementAndGet();
    return userRepository.save(
        User.builder()
            .username("first_login_user_" + n)
            .password("")
            .email("first_login_user_" + n + "@example.com")
            .enabled(true)
            .createdAt(LocalDateTime.now())
            .userType(UserType.EMPLOYEE)
            .firstLogin(true)
            .build());
  }

  private User saveUserWithPassword(String rawPassword) {
    int n = USER_SEQUENCE.incrementAndGet();
    return userRepository.save(
        User.builder()
            .username("regular_user_" + n)
            .password(passwordEncoder.encode(rawPassword))
            .email("regular_user_" + n + "@example.com")
            .enabled(true)
            .createdAt(LocalDateTime.now())
            .userType(UserType.EMPLOYEE)
            .firstLogin(false)
            .build());
  }

  /** 内部向けエンドポイント 1 件分。username を受け取ってリクエストを組み立てる。 */
  record InternalEndpoint(
      String name, java.util.function.Function<String, MockHttpServletRequestBuilder> builder) {

    MockHttpServletRequestBuilder request(String username) {
      return builder.apply(username);
    }

    @Override
    public String toString() {
      return name;
    }
  }
}
