package undecided.association.relationshipMgmt.partyRole.internal.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
}
