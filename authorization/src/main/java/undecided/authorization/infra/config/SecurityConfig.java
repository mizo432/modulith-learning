package undecided.authorization.infra.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * セキュリティ設定
 *
 * <p>Spring Securityの設定を行うクラスです。 OAuth2認可サーバーと連携して、フォームログインとAPI認証をサポートします。 REQ-00018:
 * 認可エンドポイント、トークンエンドポイントはHTTPSのみで提供すること。
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

  /**
   * パスワードエンコーダーを提供します。
   *
   * @return BCryptPasswordEncoder
   */
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  /** 内部向けAPI（backend からのサービス間呼び出し）に要求するスコープの権限名です。 */
  static final String INTERNAL_API_AUTHORITY = "SCOPE_" + OAuth2AuthorizationServerConfig.INTERNAL_SCOPE;

  /**
   * 内部向けAPIのセキュリティフィルターチェーンを設定します。
   *
   * <p>Issue #1252: /api/auth/users/** と check 系は backend からのサービス間呼び出し専用です。 この認可サーバーが client
   * credentials で発行した、auth.internal スコープ付きのアクセストークンを持つリクエストだけを受け付けます。
   *
   * @param http HttpSecurity
   * @return SecurityFilterChain
   * @throws Exception 例外
   */
  @Bean
  @Order(2)
  public SecurityFilterChain internalApiSecurityFilterChain(HttpSecurity http) throws Exception {
    http.securityMatcher(
            "/api/auth/users/**",
            "/api/auth/check-role",
            "/api/auth/check-permission",
            "/api/auth/is-authorized")
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        // REQ-00018: HTTPからHTTPSへのリダイレクトを強制する
        .redirectToHttps(Customizer.withDefaults())
        .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority(INTERNAL_API_AUTHORITY))
        .oauth2ResourceServer(resourceServer -> resourceServer.jwt(Customizer.withDefaults()));

    return http.build();
  }

  /**
   * デフォルトのセキュリティフィルターチェーンを設定します。 フォームログインとAPI認証をサポートします。
   *
   * @param http HttpSecurity
   * @return SecurityFilterChain
   * @throws Exception 例外
   */
  @Bean
  @Order(3)
  public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        // REQ-00018: HTTPからHTTPSへのリダイレクトを強制する
        .redirectToHttps(Customizer.withDefaults())
        .authorizeHttpRequests(
            auth ->
                // Issue #1252: 未認証で公開するのはログインAPIだけにする
                auth.requestMatchers("/api/auth/login")
                    .permitAll()
                    .requestMatchers("/login", "/login/**")
                    .permitAll()
                    .requestMatchers("/css/**", "/js/**", "/images/**")
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .formLogin(formLogin -> formLogin.loginPage("/login").permitAll());

    return http.build();
  }
}
