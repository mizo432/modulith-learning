package undecided.authorization.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import jakarta.servlet.Filter;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import undecided.authorization.domain.model.role.RoleRepository;
import undecided.authorization.domain.model.user.User;
import undecided.authorization.domain.model.user.UserRepository;
import undecided.authorization.domain.model.user.UserType;
import undecided.authorization.support.JsonTestSupport;

/**
 * Issue #1253: GET /api/users・/api/users/{id} の認可と、応答からのパスワードハッシュ除去のテスト。
 *
 * <p>受入条件:
 *
 * <ul>
 *   <li>ROLE_USER で GET /api/users・/api/users/{id} が 403
 *   <li>レスポンスにパスワードハッシュが含まれない
 *   <li>管理者の正規利用（一覧・詳細の取得、ユーザー作成）が動作する
 * </ul>
 *
 * <p>本番の SecurityFilterChain とメソッドセキュリティをそのまま通すため、springSecurityFilterChain を MockMvc に追加し、
 * 認証済みの SecurityContext をセッションに入れて送る。既存チェーンは redirectToHttps を使うため、全リクエストを https で送る。
 */
@Tag("medium")
@DisplayName("ユーザー参照APIの認可とパスワード秘匿（Issue #1253）")
@SpringBootTest(
    properties = {
      "OAUTH2_INTERNAL_CLIENT_ID=backend",
      "OAUTH2_INTERNAL_CLIENT_SECRET=",
      "AUTH_ADMIN_INITIAL_PASSWORD=   "
    })
@ActiveProfiles("test")
@Import(UserControllerSecurityTest.TestcontainersConfig.class)
class UserControllerSecurityTest {

  private static final AtomicInteger USER_SEQUENCE = new AtomicInteger();
  private static final String RAW_PASSWORD = "plainPassword123";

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
  @Autowired private RoleRepository roleRepository;
  @Autowired private PasswordEncoder passwordEncoder;

  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  private MockMvc mockMvc;

  @BeforeEach
  void setUpMockMvc() {
    mockMvc =
        MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();
  }

  @Nested
  @DisplayName("ROLE_USER による参照")
  class AsUser {

    @Test
    @DisplayName("GET /api/users は 403 になり、ユーザー情報を返さない")
    void shouldForbidListForUserRole() throws Exception {
      // Given
      User other = saveUser("ROLE_USER");
      User caller = saveUser("ROLE_USER");

      // When
      MvcResult result = perform(get("/api/users").session(sessionOf(caller, "ROLE_USER")));

      // Then
      assertThat(result.getResponse().getStatus()).as("一般ユーザーは一覧を取得できないこと").isEqualTo(403);
      assertThat(result.getResponse().getContentAsString())
          .as("拒否応答に他ユーザーの情報が含まれないこと")
          .doesNotContain(other.getUsername());
    }

    @Test
    @DisplayName("GET /api/users/{id} は他人の ID で 403 になる")
    void shouldForbidOtherUserDetailForUserRole() throws Exception {
      // Given
      User other = saveUser("ROLE_USER");
      User caller = saveUser("ROLE_USER");

      // When
      MvcResult result =
          perform(get("/api/users/{id}", other.getId()).session(sessionOf(caller, "ROLE_USER")));

      // Then
      assertThat(result.getResponse().getStatus()).as("他人の詳細を取得できないこと").isEqualTo(403);
      assertThat(result.getResponse().getContentAsString())
          .as("拒否応答に対象ユーザーの情報が含まれないこと")
          .doesNotContain(other.getUsername());
    }

    @Test
    @DisplayName("GET /api/users/{id} は自分の ID でも 403 になる")
    void shouldForbidOwnDetailForUserRole() throws Exception {
      // Given
      User caller = saveUser("ROLE_USER");

      // When
      MvcResult result =
          perform(get("/api/users/{id}", caller.getId()).session(sessionOf(caller, "ROLE_USER")));

      // Then
      assertThat(result.getResponse().getStatus())
          .as("受入条件は対象 ID を限定しないため、本人の ID でも 403 になること")
          .isEqualTo(403);
    }

    @Test
    @DisplayName("GET /api/users/{id} は存在しない ID でも 404 ではなく 403 になる")
    void shouldForbidMissingDetailForUserRole() throws Exception {
      // Given
      User caller = saveUser("ROLE_USER");

      // When
      MvcResult result =
          perform(get("/api/users/{id}", Long.MAX_VALUE).session(sessionOf(caller, "ROLE_USER")));

      // Then
      assertThat(result.getResponse().getStatus())
          .as("認可より先に存在有無を返さないこと")
          .isEqualTo(403);
    }
  }

  @Nested
  @DisplayName("ROLE_ADMIN による参照")
  class AsAdmin {

    @Test
    @DisplayName("GET /api/users は 200 で一覧を返し、パスワードハッシュを含まない")
    void shouldListUsersWithoutPasswordHash() throws Exception {
      // Given
      User target = saveUser("ROLE_USER");
      User admin = saveUser("ROLE_ADMIN");

      // When
      MvcResult result = perform(get("/api/users").session(sessionOf(admin, "ROLE_ADMIN")));

      // Then
      assertThat(result.getResponse().getStatus()).as("管理者は一覧を取得できること").isEqualTo(200);
      JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsString());
      assertThat(body.isArray()).as("一覧が配列で返ること").isTrue();
      assertThat(body.values())
          .as("作成したユーザーが一覧に含まれること")
          .anyMatch(element -> target.getUsername().equals(element.path("username").asString()));
      assertNoPasswordHash(body, target, admin);
    }

    @Test
    @DisplayName("GET /api/users/{id} は 200 で詳細を返し、パスワードハッシュを含まない")
    void shouldGetUserWithoutPasswordHash() throws Exception {
      // Given
      User target = saveUser("ROLE_USER");
      User admin = saveUser("ROLE_ADMIN");

      // When
      MvcResult result =
          perform(get("/api/users/{id}", target.getId()).session(sessionOf(admin, "ROLE_ADMIN")));

      // Then
      assertThat(result.getResponse().getStatus()).as("管理者は詳細を取得できること").isEqualTo(200);
      JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsString());
      assertThat(body.path("username").asString())
          .as("指定したユーザーの詳細が返ること")
          .isEqualTo(target.getUsername());
      assertNoPasswordHash(body, target);
    }

    @Test
    @DisplayName("GET /api/users/{id} は存在しない ID で 404 になる")
    void shouldReturnNotFoundForMissingUser() throws Exception {
      // Given
      User admin = saveUser("ROLE_ADMIN");

      // When
      MvcResult result =
          perform(get("/api/users/{id}", Long.MAX_VALUE).session(sessionOf(admin, "ROLE_ADMIN")));

      // Then
      assertThat(result.getResponse().getStatus()).as("従来どおり 404 になること").isEqualTo(404);
    }
  }

  @Nested
  @DisplayName("管理者の作成フローの維持")
  class AdminWriteFlow {

    @Test
    @DisplayName("POST /api/users でパスワード付きのユーザーを作成でき、応答にパスワードハッシュを含まない")
    void shouldCreateUserWithPassword() throws Exception {
      // Given
      User admin = saveUser("ROLE_ADMIN");
      String username = "created_user_" + USER_SEQUENCE.incrementAndGet();
      String request =
          """
          {"username":"%s","password":"%s","email":"%s@example.com",\
          "userType":"EMPLOYEE","roles":["ROLE_USER"]}
          """
              .formatted(username, RAW_PASSWORD, username);

      // When
      MvcResult result =
          perform(
              post("/api/users")
                  .session(sessionOf(admin, "ROLE_ADMIN"))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(request));

      // Then
      assertThat(result.getResponse().getStatus()).as("管理者はユーザーを作成できること").isEqualTo(200);
      User created = userRepository.findByUsername(username).orElseThrow();
      assertThat(passwordEncoder.matches(RAW_PASSWORD, created.getPassword()))
          .as("リクエストのパスワードが受け取られ、ハッシュ化して保存されること")
          .isTrue();
      JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsString());
      assertThat(body.path("username").asString()).isEqualTo(username);
      assertNoPasswordHash(body, created);
    }
  }

  @Nested
  @DisplayName("未認証の参照")
  class Unauthenticated {

    @Test
    @DisplayName("GET /api/users は従来どおり拒否され、ユーザー情報を返さない")
    void shouldRejectListWithoutAuthentication() throws Exception {
      // Given
      User target = saveUser("ROLE_USER");

      // When
      MvcResult result = perform(get("/api/users"));

      // Then
      assertThat(result.getResponse().getStatus())
          .as("未認証では一覧が返らないこと（ログインへの誘導または拒否）")
          .isIn(302, 401, 403);
      assertThat(result.getResponse().getContentAsString())
          .as("ユーザー情報が含まれないこと")
          .doesNotContain(target.getUsername());
    }
  }

  /**
   * 受入条件「管理者の正規利用が動作する」を、実際の認証経路で確かめる。
   *
   * <p>既定チェーンの認証手段はフォームログインだけのため、セッションに SecurityContext を直接入れず、POST /login で得たセッションで呼ぶ。
   */
  @Nested
  @DisplayName("フォームログインしたセッションでの参照")
  class WithFormLogin {

    @Test
    @DisplayName("ROLE_ADMIN はログインでき、そのセッションで GET /api/users が 200 になり、パスワードハッシュを含まない")
    void shouldListUsersAfterAdminLogin() throws Exception {
      // Given
      User target = saveUser("ROLE_USER");
      User admin = saveUser("ROLE_ADMIN");
      MockHttpSession session = login(admin);

      // When
      MvcResult result = perform(get("/api/users").session(session));

      // Then
      assertThat(result.getResponse().getStatus()).as("管理者は一覧を取得できること").isEqualTo(200);
      JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsString());
      assertThat(body.values())
          .as("作成したユーザーが一覧に含まれること")
          .anyMatch(element -> target.getUsername().equals(element.path("username").asString()));
      assertNoPasswordHash(body, target, admin);
    }

    @Test
    @DisplayName("ROLE_ADMIN でログインしたセッションで GET /api/users/{id} が 200 になる")
    void shouldGetUserAfterAdminLogin() throws Exception {
      // Given
      User target = saveUser("ROLE_USER");
      User admin = saveUser("ROLE_ADMIN");
      MockHttpSession session = login(admin);

      // When
      MvcResult result = perform(get("/api/users/{id}", target.getId()).session(session));

      // Then
      assertThat(result.getResponse().getStatus()).as("管理者は詳細を取得できること").isEqualTo(200);
      JsonNode body = jsonMapper.readTree(result.getResponse().getContentAsString());
      assertThat(body.path("username").asString()).isEqualTo(target.getUsername());
    }

    @Test
    @DisplayName("ROLE_USER でログインしたセッションでは GET /api/users が 403 になる")
    void shouldForbidListAfterUserLogin() throws Exception {
      // Given
      User other = saveUser("ROLE_USER");
      User caller = saveUser("ROLE_USER");
      MockHttpSession session = login(caller);

      // When
      MvcResult result = perform(get("/api/users").session(session));

      // Then
      assertThat(result.getResponse().getStatus()).as("一般ユーザーは一覧を取得できないこと").isEqualTo(403);
      assertThat(result.getResponse().getContentAsString())
          .as("拒否応答に他ユーザーの情報が含まれないこと")
          .doesNotContain(other.getUsername());
    }

    /** POST /login でログインし、成功したことを確かめてから、そのセッションを返す。 */
    private MockHttpSession login(User user) throws Exception {
      MvcResult result =
          perform(
              post("/login")
                  .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                  .param("username", user.getUsername())
                  .param("password", RAW_PASSWORD));
      assertThat(result.getResponse().getRedirectedUrl())
          .as("前提: %s のログインが失敗画面へ転送されないこと", user.getUsername())
          .isNotNull()
          .doesNotContain("/login?error");
      MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
      assertThat(session).as("前提: ログインでセッションが作られること").isNotNull();
      return session;
    }
  }

  /** 応答 JSON の全階層に、password を名前に含む項目と、保存済みのパスワードハッシュが現れないことを確かめる。 */
  private static void assertNoPasswordHash(JsonNode body, User... users) {
    assertThat(JsonTestSupport.allPropertyNames(body))
        .as("password を名前に含むプロパティが出ないこと（大小文字を問わない）")
        .noneMatch(name -> name.toLowerCase(Locale.ROOT).contains("password"));
    List<String> values = JsonTestSupport.allScalarValues(body);
    for (User user : users) {
      assertThat(values)
          .as("%s のパスワードハッシュがどの値にも含まれないこと", user.getUsername())
          .noneMatch(value -> value.contains(user.getPassword()));
    }
    assertThat(values)
        .as("BCrypt 形式のハッシュがどの値にも含まれないこと")
        .noneMatch(value -> value.startsWith("$2a$") || value.startsWith("$2b$"));
  }

  /** 指定したロールだけを持つ認証済み SecurityContext を入れたセッションを作る。 */
  private static MockHttpSession sessionOf(User user, String authority) {
    SecurityContextImpl securityContext =
        new SecurityContextImpl(
            UsernamePasswordAuthenticationToken.authenticated(
                user.getUsername(), null, List.of(new SimpleGrantedAuthority(authority))));
    MockHttpSession session = new MockHttpSession();
    session.setAttribute(
        HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, securityContext);
    return session;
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

  /** BCrypt でハッシュ化したパスワードと、指定したロールを持つユーザーを保存する。 */
  private User saveUser(String roleName) {
    int n = USER_SEQUENCE.incrementAndGet();
    User user =
        User.builder()
            .username("user_api_test_" + n)
            .password(passwordEncoder.encode(RAW_PASSWORD))
            .email("user_api_test_" + n + "@example.com")
            .enabled(true)
            .createdAt(LocalDateTime.now())
            .userType(UserType.EMPLOYEE)
            .firstLogin(false)
            .build();
    user.addRole(roleRepository.findByName(roleName).orElseThrow());
    return userRepository.save(user);
  }
}
