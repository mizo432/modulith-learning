package undecided.association.relationshipMgmt.partyRole.internal.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistory;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** RoleCommandImpl の単体テスト（UC-AS-PARTY-ROLE-001）。 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RoleCommandImpl")
class RoleCommandImplTest {

  @Mock private RoleRepository roleRepository;

  @Mock private RoleChangeHistoryRepository historyRepository;

  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  private final Clock clock =
      Clock.fixed(Instant.parse("2026-12-06T01:00:00Z"), ZoneOffset.UTC);

  private RoleCommandImpl command;

  @BeforeEach
  void setUp() {
    command = new RoleCommandImpl(roleRepository, historyRepository, snowflakeIdGenerator, clock);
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

  @Test
  @DisplayName("ロール定義を更新できる")
  void shouldUpdateRole() {
    Role current = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    Role incoming =
        Role.create(
            SnowflakeId.of(3001L),
            "ROLE_SUPER",
            "スーパー管理者",
            "ADMIN",
            "説明",
            LocalDateTime.of(2026, 2, 1, 0, 0),
            LocalDateTime.of(2026, 12, 31, 0, 0));
    when(roleRepository.findById(SnowflakeId.of(3001L))).thenReturn(Optional.of(current));
    when(roleRepository.existsByRoleCode("ROLE_SUPER")).thenReturn(false);

    command.update(SnowflakeId.of(3001L), incoming);

    assertThat(current.getRoleCode()).isEqualTo("ROLE_SUPER");
    assertThat(current.getRoleName()).isEqualTo("スーパー管理者");
    assertThat(current.getDescription()).isEqualTo("説明");
    assertThat(current.getValidFrom()).isEqualTo(LocalDateTime.of(2026, 2, 1, 0, 0));
    assertThat(current.getValidTo()).isEqualTo(LocalDateTime.of(2026, 12, 31, 0, 0));
    verify(roleRepository).save(current);
  }

  @Test
  @DisplayName("更新対象のロールが存在しない場合は例外になる")
  void shouldThrowWhenRoleNotFoundOnUpdate() {
    Role incoming = role("ROLE_SUPER", "スーパー管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    when(roleRepository.findById(SnowflakeId.of(3001L))).thenReturn(Optional.empty());

    assertThatThrownBy(() -> command.update(SnowflakeId.of(3001L), incoming))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessage("Role not found: 3001");
  }

  @Test
  @DisplayName("更新時にロール名が空の場合は例外になる")
  void shouldThrowWhenRoleNameIsEmptyOnUpdate() {
    Role current = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    Role incoming = role("ROLE_ADMIN", "", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    when(roleRepository.findById(SnowflakeId.of(3001L))).thenReturn(Optional.of(current));

    assertThatThrownBy(() -> command.update(SnowflakeId.of(3001L), incoming))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("roleName is required");
  }

  @Test
  @DisplayName("更新時に有効終了日が有効開始日より前の場合は例外になる")
  void shouldThrowWhenValidToIsBeforeValidFromOnUpdate() {
    Role current = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    Role incoming =
        role(
            "ROLE_ADMIN",
            "管理者",
            "ADMIN",
            LocalDateTime.of(2026, 2, 1, 0, 0),
            LocalDateTime.of(2026, 1, 1, 0, 0));
    when(roleRepository.findById(SnowflakeId.of(3001L))).thenReturn(Optional.of(current));

    assertThatThrownBy(() -> command.update(SnowflakeId.of(3001L), incoming))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("validTo must not be before validFrom");
  }

  @Test
  @DisplayName("更新時にロールコードが他のロールと重複する場合は例外になる")
  void shouldThrowWhenRoleCodeIsDuplicatedOnUpdate() {
    Role current = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    Role incoming = role("ROLE_OTHER", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    when(roleRepository.findById(SnowflakeId.of(3001L))).thenReturn(Optional.of(current));
    when(roleRepository.existsByRoleCode("ROLE_OTHER")).thenReturn(true);

    assertThatThrownBy(() -> command.update(SnowflakeId.of(3001L), incoming))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Role code already exists: ROLE_OTHER");
  }

  @Test
  @DisplayName("ロールコードを変えなければ重複チェックなしで更新できる")
  void shouldUpdateRoleWhenRoleCodeIsUnchanged() {
    Role current = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    Role incoming = role("ROLE_ADMIN", "管理者（改）", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    when(roleRepository.findById(SnowflakeId.of(3001L))).thenReturn(Optional.of(current));

    command.update(SnowflakeId.of(3001L), incoming);

    assertThat(current.getRoleName()).isEqualTo("管理者（改）");
    verify(roleRepository).save(current);
  }

  @Test
  @DisplayName("登録すると変更履歴にCREATEが記録される")
  void shouldRecordCreateHistoryOnInsert() {
    Role role = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    when(roleRepository.existsById(any())).thenReturn(false);
    when(roleRepository.existsByRoleCode("ROLE_ADMIN")).thenReturn(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(SnowflakeId.of(9001L));

    command.insert(role);

    ArgumentCaptor<RoleChangeHistory> captor = ArgumentCaptor.forClass(RoleChangeHistory.class);
    verify(historyRepository).save(captor.capture());
    RoleChangeHistory history = captor.getValue();
    assertThat(history.getHistoryId()).isEqualTo(SnowflakeId.of(9001L));
    assertThat(history.getRoleId()).isEqualTo(SnowflakeId.of(3001L));
    assertThat(history.getRoleName()).isEqualTo("管理者");
    assertThat(history.getChangeType()).isEqualTo(RoleChangeHistory.CHANGE_TYPE_CREATE);
    assertThat(history.getChangedAt()).isEqualTo(LocalDateTime.of(2026, 12, 6, 1, 0));
    assertThat(history.getSummary()).isEqualTo("ロール定義を登録しました");
  }

  @Test
  @DisplayName("更新すると変更履歴にUPDATEが記録される")
  void shouldRecordUpdateHistoryOnUpdate() {
    Role current = role("ROLE_ADMIN", "管理者", "ADMIN", LocalDateTime.of(2026, 1, 1, 0, 0), null);
    Role incoming =
        Role.create(
            SnowflakeId.of(3001L),
            "ROLE_SUPER",
            "スーパー管理者",
            "ADMIN",
            "説明",
            LocalDateTime.of(2026, 2, 1, 0, 0),
            LocalDateTime.of(2026, 12, 31, 0, 0));
    when(roleRepository.findById(SnowflakeId.of(3001L))).thenReturn(Optional.of(current));
    when(roleRepository.existsByRoleCode("ROLE_SUPER")).thenReturn(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(SnowflakeId.of(9002L));

    command.update(SnowflakeId.of(3001L), incoming);

    ArgumentCaptor<RoleChangeHistory> captor = ArgumentCaptor.forClass(RoleChangeHistory.class);
    verify(historyRepository).save(captor.capture());
    RoleChangeHistory history = captor.getValue();
    assertThat(history.getRoleId()).isEqualTo(SnowflakeId.of(3001L));
    assertThat(history.getRoleName()).isEqualTo("スーパー管理者");
    assertThat(history.getChangeType()).isEqualTo(RoleChangeHistory.CHANGE_TYPE_UPDATE);
    assertThat(history.getChangedAt()).isEqualTo(LocalDateTime.of(2026, 12, 6, 1, 0));
    assertThat(history.getSummary()).isEqualTo("ロール定義を更新しました");
  }
}
