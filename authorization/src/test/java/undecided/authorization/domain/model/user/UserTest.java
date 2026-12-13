package undecided.authorization.domain.model.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import undecided.authorization.support.JsonTestSupport;

/** {@code UserTest} は、Userエンティティの単体テストクラスです。 */
@Tag("small")
@DisplayName("Userエンティティの単体テスト")
class UserTest {

  @Nested
  @DisplayName("firstLogin関連メソッドのテスト")
  class FirstLoginTest {

    @Test
    @DisplayName("デフォルトではfirstLoginがfalseであること")
    void shouldHaveFirstLoginFalseByDefault() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("password")
              .email("test@example.com")
              .enabled(true)
              .build();

      // Assert
      assertThat(user.isFirstLogin()).as("デフォルトではfirstLoginがfalseであること").isFalse();
    }

    @Test
    @DisplayName("firstLoginをtrueに設定した場合、isFirstLoginがtrueを返すこと")
    void shouldReturnTrueWhenFirstLoginSetToTrue() {
      // Arrange
      User user =
          User.builder()
              .username("admin")
              .password("admin")
              .email("admin@example.com")
              .enabled(true)
              .firstLogin(true)
              .build();

      // Assert
      assertThat(user.isFirstLogin()).as("firstLoginがtrueに設定されていること").isTrue();
    }

    @Test
    @DisplayName("setFirstLoginCompleteを呼び出した後、isFirstLoginがfalseを返すこと")
    void shouldReturnFalseAfterSetFirstLoginComplete() {
      // Arrange
      User user =
          User.builder()
              .username("admin")
              .password("admin")
              .email("admin@example.com")
              .enabled(true)
              .firstLogin(true)
              .build();

      // Act
      user.setFirstLoginComplete();

      // Assert
      assertThat(user.isFirstLogin())
          .as("setFirstLoginComplete呼び出し後にfirstLoginがfalseになること")
          .isFalse();
    }

    @Test
    @DisplayName("firstLoginがfalseの状態でsetFirstLoginCompleteを呼び出してもfalseのままであること")
    void shouldRemainFalseWhenSetFirstLoginCompleteCalledOnFalseUser() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("password")
              .email("test@example.com")
              .enabled(true)
              .firstLogin(false)
              .build();

      // Act
      user.setFirstLoginComplete();

      // Assert
      assertThat(user.isFirstLogin())
          .as("firstLoginがfalseの状態でsetFirstLoginCompleteを呼び出してもfalseのままであること")
          .isFalse();
    }

    @Test
    @DisplayName("firstLoginフラグのセッターで値を変更できること")
    void shouldUpdateFirstLoginViaSetter() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("password")
              .email("test@example.com")
              .enabled(true)
              .firstLogin(false)
              .build();

      // Act
      user.setFirstLogin(true);

      // Assert
      assertThat(user.isFirstLogin()).as("セッターでfirstLoginをtrueに設定できること").isTrue();
    }
  }

  @Nested
  @DisplayName("employeeId関連メソッドのテスト")
  class EmployeeIdTest {

    @Test
    @DisplayName("employeeIdのデフォルト値がnullであること")
    void shouldHaveEmployeeIdNullByDefault() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("password")
              .email("test@example.com")
              .enabled(true)
              .build();

      // Assert
      assertThat(user.getEmployeeId()).as("デフォルトではemployeeIdがnullであること").isNull();
      assertThat(user.getEmployeeIdAsString())
          .as("getEmployeeIdAsStringもnullを返すこと")
          .isNull();
    }

    @Test
    @DisplayName("employeeIdを設定できること")
    void shouldSetEmployeeId() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("password")
              .email("test@example.com")
              .enabled(true)
              .employeeId(12345678901234567L)
              .build();

      // Assert
      assertThat(user.getEmployeeId()).isEqualTo(12345678901234567L);
      assertThat(user.getEmployeeIdAsString()).isEqualTo("12345678901234567");
    }

    @Test
    @DisplayName("employeeIdがnullの場合、getEmployeeIdAsStringがnullを返すこと")
    void shouldReturnNullStringWhenEmployeeIdIsNull() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("password")
              .email("test@example.com")
              .enabled(true)
              .build();

      // Assert
      assertThat(user.getEmployeeIdAsString()).isNull();
    }
  }

  @Nested
  @DisplayName("toStringメソッドのテスト")
  class ToStringTest {

    @Test
    @DisplayName("toStringは機微な情報をマスクして出力すること")
    void shouldMaskSensitiveDataInToString() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("secret123")
              .email("taro@example.com")
              .firstName("太郎")
              .lastName("山田")
              .enabled(true)
              .build();

      // Act
      String result = user.toString();

      // Assert
      assertThat(result).as("toStringがnullでないこと").isNotNull();
      assertThat(result).as("パスワードがマスクされること").doesNotContain("secret123");
      assertThat(result).as("firstNameがマスクされること").doesNotContain("太郎");
      assertThat(result).as("lastNameがマスクされること").doesNotContain("山田");
      assertThat(result).as("firstNameの最初の文字のみ表示されること").contains("太*");
      assertThat(result).as("lastNameの最初の文字のみ表示されること").contains("山*");
      assertThat(result).as("emailがマスクされること").doesNotContain("taro@");
      assertThat(result).as("emailの最初の文字とドメインが表示されること").contains("t***@example.com");
    }

    @Test
    @DisplayName("toStringでnullフィールドが正しく処理されること")
    void shouldHandleNullFieldsInToString() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("password")
              .email("test@example.com")
              .enabled(true)
              .build();

      // Act
      String result = user.toString();

      // Assert
      assertThat(result).as("toStringがnullでないこと").isNotNull();
      assertThat(result).as("firstNameがnullでもエラーにならないこと").contains("firstName='null'");
      assertThat(result).as("lastNameがnullでもエラーにならないこと").contains("lastName='null'");
    }

    @Test
    @DisplayName("toStringで空文字のemailが正しく処理されること")
    void shouldHandleEmptyEmailInToString() {
      // Arrange
      User user =
          User.builder()
              .username("testuser")
              .password("password")
              .email("")
              .firstName("Taro")
              .lastName("Yamada")
              .enabled(true)
              .build();

      // Act
      String result = user.toString();

      // Assert
      assertThat(result).as("toStringがnullでないこと").isNotNull();
      assertThat(result).as("空文字のemailがそのまま出力されること").contains("email=''");
    }
  }

  /**
   * Issue #1253: User エンティティを JSON にしても、パスワード（ハッシュ）が出ないこと（DTO 化に加えた二重の防御）。
   *
   * <p>作成・更新・ロール付与・プロフィール更新の応答は User をそのまま返すため、エンティティ側でも秘匿する。
   */
  @Nested
  @DisplayName("JSONシリアライズのテスト（Issue #1253）")
  class JsonSerializationTest {

    private static final String PASSWORD_HASH =
        "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private User userWithPasswordHash() {
      return User.builder()
          .username("json_user")
          .password(PASSWORD_HASH)
          .email("json_user@example.com")
          .enabled(true)
          .employeeId(12345678901234567L)
          .build();
    }

    @Test
    @DisplayName("JSONにパスワードの項目が含まれないこと")
    void shouldNotSerializePasswordProperty() {
      // Given
      User user = userWithPasswordHash();

      // When
      JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(user));

      // Then
      assertThat(JsonTestSupport.allPropertyNames(json))
          .as("password を名前に含むプロパティが出ないこと（大小文字を問わない）")
          .noneMatch(name -> name.toLowerCase(Locale.ROOT).contains("password"));
      assertThat(JsonTestSupport.allScalarValues(json))
          .as("パスワードハッシュがどの値にも含まれないこと")
          .noneMatch(value -> value.contains(PASSWORD_HASH));
      assertThat(json.path("username").asString())
          .as("パスワード以外の項目は従来どおり出ること")
          .isEqualTo("json_user");
    }

    @Test
    @DisplayName("employeeIdは従来どおり文字列で出ること")
    void shouldKeepEmployeeIdAsString() {
      // Given
      User user = userWithPasswordHash();

      // When
      JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(user));

      // Then
      assertThat(json.path("employeeId").isString()).as("employeeId が文字列であること").isTrue();
      assertThat(json.path("employeeId").asString()).isEqualTo("12345678901234567");
    }
  }
}
