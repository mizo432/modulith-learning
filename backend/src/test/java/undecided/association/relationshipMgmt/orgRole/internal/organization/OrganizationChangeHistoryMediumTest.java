package undecided.association.relationshipMgmt.orgRole.internal.organization;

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
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistory;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistoryQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** 組織変更履歴の統合テストです。変更操作による履歴の記録と検索を実 DB で検証します（UC-AS-ORG-013）。 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("組織変更履歴の統合テスト")
class OrganizationChangeHistoryMediumTest {

  private static final LocalDateTime VALID_FROM = LocalDateTime.of(2026, 1, 1, 0, 0);

  @Autowired private OrganizationCommand organizationCommand;

  @Autowired private OrganizationRepository organizationRepository;

  @Autowired private OrganizationChangeHistoryRepository historyRepository;

  @Autowired private OrganizationChangeHistoryQuery historyQuery;

  @BeforeEach
  void setUp() {
    historyRepository.deleteAll();
    organizationRepository.deleteAll();
  }

  private Organization org(SnowflakeId id, long partyId, String code, String name) {
    return new Organization(id, SnowflakeId.of(partyId), code, name, "DEPARTMENT", null, "ACTIVE", VALID_FROM);
  }

  @Test
  @DisplayName("組織を更新するとUPDATEの履歴が記録され、組織IDで検索できること")
  void shouldRecordUpdateHistory() {
    SnowflakeId id = SnowflakeId.of(1000000021L);
    organizationRepository.save(org(id, 9000000021L, "ORG-H-001", "旧名称"));

    organizationCommand.update(id, org(id, 9000000021L, "ORG-H-001", "新名称"));

    List<OrganizationChangeHistory> result = historyQuery.search(id, null, null, null);
    assertThat(result).hasSize(1);
    assertThat(result.get(0).getChangeType()).isEqualTo(OrganizationChangeHistory.CHANGE_TYPE_UPDATE);
    assertThat(result.get(0).getOrganizationName()).isEqualTo("新名称");
    assertThat(result.get(0).getChangedAt()).isNotNull();
  }

  @Test
  @DisplayName("階層変更と無効化でそれぞれの履歴が記録され、変更タイプで絞り込めること")
  void shouldRecordHierarchyChangeAndDeactivateHistory() {
    SnowflakeId parentId = SnowflakeId.of(1000000022L);
    SnowflakeId childId = SnowflakeId.of(1000000023L);
    organizationRepository.save(org(parentId, 9000000022L, "ORG-H-002", "親組織"));
    organizationRepository.save(org(childId, 9000000023L, "ORG-H-003", "子組織"));

    organizationCommand.changeParent(childId, parentId);
    organizationCommand.deactivate(childId);

    assertThat(historyQuery.search(childId, null, null, null)).hasSize(2);
    List<OrganizationChangeHistory> hierarchyOnly =
        historyQuery.search(childId, OrganizationChangeHistory.CHANGE_TYPE_HIERARCHY_CHANGE, null, null);
    assertThat(hierarchyOnly).hasSize(1);
    assertThat(historyQuery.search(childId, OrganizationChangeHistory.CHANGE_TYPE_DEACTIVATE, null, null))
        .hasSize(1);
    assertThat(historyQuery.search(parentId, null, null, null)).isEmpty();
  }

  @Test
  @DisplayName("変更日時の範囲で絞り込めること")
  void shouldFilterByChangedAtRange() {
    SnowflakeId id = SnowflakeId.of(1000000024L);
    organizationRepository.save(org(id, 9000000024L, "ORG-H-004", "組織"));
    organizationCommand.update(id, org(id, 9000000024L, "ORG-H-004", "組織改"));

    assertThat(historyQuery.search(id, null, LocalDateTime.of(2999, 1, 1, 0, 0), null)).isEmpty();
    assertThat(historyQuery.search(id, null, null, LocalDateTime.of(2000, 1, 1, 0, 0))).isEmpty();
    assertThat(historyQuery.search(id, null, LocalDateTime.of(2000, 1, 1, 0, 0), LocalDateTime.of(2999, 1, 1, 0, 0)))
        .hasSize(1);
  }
}
