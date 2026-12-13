package undecided.generic.accountMgmt.internal.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.web.client.RestClient;
import undecided.supporting.http.LoggingClientHttpRequestInterceptor;

/**
 * アカウント管理モジュールの設定クラスです。
 *
 * <p>authorizationサービスとの通信に使用するRestClientを提供します。
 *
 * <p>Issue #1252: authorization サービスの内部向けAPIはサービス間認証を要求するため、この RestClient は client
 * credentials で取得したアクセストークンを、すべてのリクエストに Bearer トークンとして付けます。
 * トークンの取得・キャッシュ・期限切れ時の再取得は Spring Security の OAuth2 クライアントに任せます。
 */
@Configuration
@EnableConfigurationProperties(AuthorizationClientProperties.class)
public class AccountManagementConfig {

  private static final String AUTHORIZATION_CLIENT_REGISTRATION_ID = "authorization-service";

  @Bean
  public RestClient accountManagementRestClient(AuthorizationClientProperties properties) {
    OAuth2ClientHttpRequestInterceptor serviceTokenInterceptor =
        new OAuth2ClientHttpRequestInterceptor(authorizedClientManager(properties));
    serviceTokenInterceptor.setClientRegistrationIdResolver(
        request -> AUTHORIZATION_CLIENT_REGISTRATION_ID);

    return RestClient.builder()
        .requestInterceptor(new LoggingClientHttpRequestInterceptor())
        .requestInterceptor(serviceTokenInterceptor)
        .build();
  }

  private static OAuth2AuthorizedClientManager authorizedClientManager(
      AuthorizationClientProperties properties) {
    ClientRegistration registration =
        ClientRegistration.withRegistrationId(AUTHORIZATION_CLIENT_REGISTRATION_ID)
            .tokenUri(properties.tokenUri())
            .clientId(properties.clientId())
            .clientSecret(properties.clientSecret())
            .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
            .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
            .scope(properties.scope())
            .build();
    InMemoryClientRegistrationRepository registrations =
        new InMemoryClientRegistrationRepository(registration);

    AuthorizedClientServiceOAuth2AuthorizedClientManager manager =
        new AuthorizedClientServiceOAuth2AuthorizedClientManager(
            registrations, new InMemoryOAuth2AuthorizedClientService(registrations));
    manager.setAuthorizedClientProvider(
        OAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build());
    return manager;
  }
}
