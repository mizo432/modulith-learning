package undecided.authorization.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import undecided.authorization.domain.model.role.Role;
import undecided.authorization.domain.model.user.User;
import undecided.authorization.domain.model.user.UserType;
import undecided.authorization.support.JsonTestSupport;

/**
 * Issue #1253: GET /api/users・/api/users/{id} の応答 DTO（UserResponse）のテスト。
 *
 * <p>応答はパスワードを含まない DTO で返す。パスワード以外の項目名は、従来 User エンティティをそのまま返していたときの JSON に合わせる。
 */
@Tag("small")
@DisplayName("ユーザー応答DTOの単体テスト（Issue #1253）")
class UserResponseTest {

  private static final String PASSWORD_HASH =
      "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

  private final JsonMapper jsonMapper = JsonMapper.builder().build();

  private static User employeeWithAdminRole() {
    User user =
        User.builder()
            .id(42L)
            .username("response_user")
            .password(PASSWORD_HASH)
            .email("response_user@example.com")
            .firstName("太郎")
            .lastName("山田")
            .initials("TY")
            .enabled(true)
            .createdAt(LocalDateTime.of(2026, 12, 1, 9, 0))
            .userType(UserType.EMPLOYEE)
            .employeeId(12345678901234567L)
            .build();
    user.addRole(Role.builder().name("ROLE_ADMIN").build());
    return user;
  }

  @Test
  @DisplayName("パスワードの項目もハッシュ値も含まない")
  void shouldNotContainPassword() {
    // Given
    User user = employeeWithAdminRole();

    // When
    JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(UserResponse.from(user)));

    // Then
    assertThat(JsonTestSupport.allPropertyNames(json))
        .as("password を名前に含むプロパティが出ないこと（大小文字を問わない）")
        .noneMatch(name -> name.toLowerCase(Locale.ROOT).contains("password"));
    assertThat(JsonTestSupport.allScalarValues(json))
        .as("パスワードハッシュがどの値にも含まれないこと")
        .noneMatch(value -> value.contains(PASSWORD_HASH));
  }

  @Test
  @DisplayName("パスワード以外の項目を従来の項目名で写す")
  void shouldCopyFieldsExceptPassword() {
    // Given
    User user = employeeWithAdminRole();

    // When
    JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(UserResponse.from(user)));

    // Then
    assertThat(json.propertyNames())
        .as("従来の User の JSON から password だけを除いた項目であること")
        .containsExactlyInAnyOrder(
            "id",
            "username",
            "email",
            "firstName",
            "lastName",
            "initials",
            "enabled",
            "createdAt",
            "updatedAt",
            "lastLoginAt",
            "firstLogin",
            "userType",
            "employeeId",
            "roles");
    assertThat(json.path("id").asLong()).isEqualTo(42L);
    assertThat(json.path("username").asString()).isEqualTo("response_user");
    assertThat(json.path("email").asString()).isEqualTo("response_user@example.com");
    assertThat(json.path("firstName").asString()).isEqualTo("太郎");
    assertThat(json.path("lastName").asString()).isEqualTo("山田");
    assertThat(json.path("userType").asString()).isEqualTo("EMPLOYEE");
    assertThat(json.path("enabled").asBoolean()).isTrue();
  }

  @Test
  @DisplayName("employeeId は文字列で返す")
  void shouldSerializeEmployeeIdAsString() {
    // Given
    User user = employeeWithAdminRole();

    // When
    JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(UserResponse.from(user)));

    // Then
    assertThat(json.path("employeeId").isString())
        .as("JavaScript の数値精度を超えるため文字列であること")
        .isTrue();
    assertThat(json.path("employeeId").asString()).isEqualTo("12345678901234567");
  }

  @Test
  @DisplayName("roles はロール名の一覧で返し、ロールの権限などの内部構造を含まない")
  void shouldSerializeRolesAsNames() {
    // Given
    User user = employeeWithAdminRole();

    // When
    JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(UserResponse.from(user)));

    // Then
    JsonNode roles = json.path("roles");
    assertThat(roles.isArray()).as("roles が配列であること").isTrue();
    assertThat(roles.values())
        .as("各要素がロール名の文字列であること")
        .allMatch(JsonNode::isString)
        .extracting(JsonNode::asString)
        .containsExactly("ROLE_ADMIN");
  }
}
