package undecided.authorization.infra.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import undecided.authorization.domain.model.user.UserRepository;

/**
 * Issue #1252: 秘密情報（内部クライアントのシークレット、admin の初期パスワード）が未設定のときに、 誰でも使える資格情報を作らないことのテスト。
 *
 * <p>環境変数に値が入っていても結果が変わらないよう、テストプロパティで空・空白を明示的に与える。
 */
@Tag("medium")
@DisplayName("秘密情報が未設定のときの安全側の動作（Issue #1252）")
@SpringBootTest(
    properties = {
      "OAUTH2_INTERNAL_CLIENT_ID=backend",
      "OAUTH2_INTERNAL_CLIENT_SECRET=",
      "AUTH_ADMIN_INITIAL_PASSWORD=   "
    })
@ActiveProfiles("test")
@Import(UnconfiguredSecretsTest.TestcontainersConfig.class)
class UnconfiguredSecretsTest {

  @TestConfiguration
  static class TestcontainersConfig {
    @Bean
    @ServiceConnection(name = "postgresql")
    public PostgreSQLContainer<?> postgresContainer() {
      return new PostgreSQLContainer<>("postgres:17.0");
    }
  }

  @Nested
  @DisplayName("内部クライアントのシークレットが空のとき")
  class EmptyInternalClientSecret {

    @Autowired private RegisteredClientRepository registeredClientRepository;

    @Test
    @DisplayName("内部クライアントは登録されない")
    void shouldNotRegisterInternalClient() {
      assertThat(registeredClientRepository.findByClientId("backend"))
          .as("空シークレットの内部クライアントが登録されないこと")
          .isNull();
    }
  }

  @Nested
  @DisplayName("admin の初期パスワードが空白のとき")
  class BlankAdminInitialPassword {

    @Autowired private UserRepository userRepository;

    @Test
    @DisplayName("admin ユーザーを作らない")
    void shouldNotCreateAdmin() {
      assertThat(userRepository.findByUsername("admin"))
          .as("初期パスワードがないときは admin を作らないこと")
          .isEmpty();
    }

    @Test
    @DisplayName("admin 以外の初期データは作られる")
    void shouldStillCreateOtherSeedUsers() {
      assertThat(userRepository.findByUsername("partner_employee"))
          .as("admin 以外のシードは従来どおり作られること")
          .isPresent();
    }
  }
}
