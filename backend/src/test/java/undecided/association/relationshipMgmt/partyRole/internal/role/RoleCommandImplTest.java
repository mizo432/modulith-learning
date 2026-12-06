package undecided.association.relationshipMgmt.partyRole.internal.role;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.supporting.snowflake.SnowflakeId;

/** RoleCommandImpl の単体テスト（UC-AS-PARTY-ROLE-001）。 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RoleCommandImpl")
class RoleCommandImplTest {

  @Mock private RoleRepository roleRepository;

  private RoleCommandImpl command;

  @BeforeEach
  void setUp() {
    command = new RoleCommandImpl(roleRepository);
  }

  private Role role(String roleCode, String roleName, String roleTypeCode, LocalDateTime validFrom, LocalDateTime validTo) {
    return Role.create(SnowflakeId.of(3001L), roleCode, roleName, roleTypeCode, null, validFrom, validTo);
  }

  @Test
  @DisplayName("正常なロール定義を登録できる")
  void shouldInsertRole() {
    Role role = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    when(roleRepository.existsById(any())).thenReturn(false);
    when(roleRepository.existsByRoleCode("ROLE_ADMIN")).thenReturn(false);

    command.insert(role);

    verify(roleRepository).save(role);
  }

  @Test
  @DisplayName("ロールコードがnullの場合は例外になる")
  void shouldThrowWhenRoleCodeIsNull() {
    Role role = role(null, "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);

    assertThatThrownBy(() -> command.insert(role))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("roleCode is required");
  }

  @Test
  @DisplayName("ロール名が空の場合は例外になる")
  void shouldThrowWhenRoleNameIsEmpty() {
    Role role = role("ROLE_ADMIN", "", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);

    assertThatThrownBy(() -> command.insert(role))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("roleName is required");
  }

  @Test
  @DisplayName("ロール種類コードがnullの場合は例外になる")
  void shouldThrowWhenRoleTypeCodeIsNull() {
    Role role = role("ROLE_ADMIN", "管理者", null, LocalDateTime.of(2026, 1, 1, 0, 0), null);

    assertThatThrownBy(() -> command.insert(role))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("roleTypeCode is required");
  }

  @Test
  @DisplayName("有効開始日がnullの場合は例外になる")
  void shouldThrowWhenValidFromIsNull() {
    Role role = role("ROLE_ADMIN", "管理者", "ADMIN", null, null);

    assertThatThrownBy(() -> command.insert(role))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("validFrom is required");
  }

  @Test
  @DisplayName("有効終了日が有効開始日より前の場合は例外になる")
  void shouldThrowWhenValidToIsBeforeValidFrom() {
    Role role =
        role(
            "ROLE_ADMIN",
            "管理者",
            "ADMIN",
            LocalDateTime.of(2026, 2, 1, 0, 0),
            LocalDateTime.of(2026, 1, 1, 0, 0));

    assertThatThrownBy(() -> command.insert(role))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("validTo must not be before validFrom");
  }

  @Test
  @DisplayName("ロールIDが既に存在する場合は例外になる")
  void shouldThrowWhenRoleIdAlreadyExists() {
    Role role = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    when(roleRepository.existsById(any())).thenReturn(true);

    assertThatThrownBy(() -> command.insert(role))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Role id already exists: 3001");
  }

  @Test
  @DisplayName("ロールコードが既に存在する場合は例外になる")
  void shouldThrowWhenRoleCodeAlreadyExists() {
    Role role = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    when(roleRepository.existsById(any())).thenReturn(false);
    when(roleRepository.existsByRoleCode("ROLE_ADMIN")).thenReturn(true);

    assertThatThrownBy(() -> command.insert(role))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Role code already exists: ROLE_ADMIN");
  }
}
