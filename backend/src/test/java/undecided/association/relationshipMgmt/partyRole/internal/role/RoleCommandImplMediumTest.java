package undecided.association.relationshipMgmt.partyRole.internal.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.supporting.snowflake.SnowflakeId;

/** RoleCommandImpl の Medium テスト（UC-AS-PARTY-ROLE-001）。実DBで登録を確認する。 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("RoleCommandImpl（Medium）")
class RoleCommandImplMediumTest {

  @Autowired private RoleCommand command;

  @Autowired private RoleRepository roleRepository;

  // Role の単方向 OneToMany の都合で deleteAll が PostgreSQL で失敗する既知の問題があるため、
  // クリーンアップは行わず、テストごとに一意なID・コードを使う（#1179 で対応する）

  @Test
  @DisplayName("ロール定義を登録し、取得して確認できる")
  void shouldInsertAndFindRole() {
    Role role =
        Role.create(
            SnowflakeId.of(900301L),
            "ROLE805",
            "テストロール",
            "EMPLOYEE",
            "説明",
            LocalDateTime.of(2026, 1, 1, 0, 0),
            null);

    command.insert(role);

    Role found = roleRepository.findById(SnowflakeId.of(900301L)).orElseThrow();
    assertThat(found.getRoleCode()).isEqualTo("ROLE805");
    assertThat(found.getRoleName()).isEqualTo("テストロール");
    assertThat(found.getRoleTypeCode()).isEqualTo("EMPLOYEE");
  }

  @Test
  @DisplayName("同じロールコードは重複して登録できない")
  void shouldThrowWhenRoleCodeIsDuplicated() {
    command.insert(
        Role.create(
            SnowflakeId.of(900302L),
            "ROLE805DUP",
            "ロール1",
            "EMPLOYEE",
            null,
            LocalDateTime.of(2026, 1, 1, 0, 0),
            null));
    Role duplicate =
        Role.create(
            SnowflakeId.of(900303L),
            "ROLE805DUP",
            "ロール2",
            "EMPLOYEE",
            null,
            LocalDateTime.of(2026, 1, 1, 0, 0),
            null);

    assertThatThrownBy(() -> command.insert(duplicate)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("ロール定義を更新し、取得して確認できる")
  void shouldUpdateAndFindRole() {
    command.insert(
        Role.create(
            SnowflakeId.of(900401L),
            "ROLE806",
            "更新前ロール",
            "EMPLOYEE",
            null,
            LocalDateTime.of(2026, 1, 1, 0, 0),
            null));
    Role incoming =
        Role.create(
            SnowflakeId.of(900401L),
            "ROLE806U",
            "更新後ロール",
            "MANAGER",
            "更新後の説明",
            LocalDateTime.of(2026, 2, 1, 0, 0),
            LocalDateTime.of(2026, 12, 31, 0, 0));

    command.update(SnowflakeId.of(900401L), incoming);

    Role found = roleRepository.findById(SnowflakeId.of(900401L)).orElseThrow();
    assertThat(found.getRoleCode()).isEqualTo("ROLE806U");
    assertThat(found.getRoleName()).isEqualTo("更新後ロール");
    assertThat(found.getRoleTypeCode()).isEqualTo("MANAGER");
    assertThat(found.getValidTo()).isEqualTo(LocalDateTime.of(2026, 12, 31, 0, 0));
  }

  @Test
  @DisplayName("存在しないロール定義は更新できない")
  void shouldThrowWhenUpdatingUnknownRole() {
    Role incoming =
        Role.create(
            SnowflakeId.of(999997L),
            "ROLE806X",
            "存在しないロール",
            "EMPLOYEE",
            null,
            LocalDateTime.of(2026, 1, 1, 0, 0),
            null);

    assertThatThrownBy(() -> command.update(SnowflakeId.of(999997L), incoming))
        .isInstanceOf(EntityNotFoundException.class);
  }
}
