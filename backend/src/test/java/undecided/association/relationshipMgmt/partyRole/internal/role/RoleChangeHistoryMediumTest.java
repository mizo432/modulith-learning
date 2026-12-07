package undecided.association.relationshipMgmt.partyRole.internal.role;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistory;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistoryQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** ロール変更履歴の Medium テスト（UC-AS-PARTY-ROLE-008）。登録・更新で記録され、検索できることを確認する。 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("ロール変更履歴（Medium）")
class RoleChangeHistoryMediumTest {

  @Autowired private RoleCommand command;

  @Autowired private RoleChangeHistoryQuery historyQuery;

  @Autowired private RoleRepository roleRepository;

  @BeforeEach
  void setUp() {
    roleRepository.deleteAll();
  }


  @Test
  @DisplayName("登録と更新の履歴が記録され、ロールIDで新しい順に取得できる")
  void shouldRecordAndSearchHistory() {
    SnowflakeId roleId = SnowflakeId.of(900501L);
    command.insert(
        Role.create(
            roleId,
            "ROLE807",
            "履歴テストロール",
            "EMPLOYEE",
            null,
            LocalDateTime.of(2026, 1, 1, 0, 0),
            null));
    command.update(
        roleId,
        Role.create(
            roleId,
            "ROLE807",
            "履歴テストロール（改）",
            "EMPLOYEE",
            null,
            LocalDateTime.of(2026, 1, 1, 0, 0),
            null));

    List<RoleChangeHistory> histories = historyQuery.search(roleId, null, null, null);

    assertThat(histories).hasSize(2);
    assertThat(histories.get(0).getChangeType()).isEqualTo(RoleChangeHistory.CHANGE_TYPE_UPDATE);
    assertThat(histories.get(0).getRoleName()).isEqualTo("履歴テストロール（改）");
    assertThat(histories.get(1).getChangeType()).isEqualTo(RoleChangeHistory.CHANGE_TYPE_CREATE);
    assertThat(histories.get(1).getRoleName()).isEqualTo("履歴テストロール");
  }

  @Test
  @DisplayName("変更タイプで履歴を絞り込める")
  void shouldSearchHistoryByChangeType() {
    SnowflakeId roleId = SnowflakeId.of(900502L);
    command.insert(
        Role.create(
            roleId,
            "ROLE807B",
            "絞り込みテストロール",
            "EMPLOYEE",
            null,
            LocalDateTime.of(2026, 1, 1, 0, 0),
            null));

    List<RoleChangeHistory> creates =
        historyQuery.search(roleId, RoleChangeHistory.CHANGE_TYPE_CREATE, null, null);
    List<RoleChangeHistory> updates =
        historyQuery.search(roleId, RoleChangeHistory.CHANGE_TYPE_UPDATE, null, null);

    assertThat(creates).hasSize(1);
    assertThat(updates).isEmpty();
  }
}
