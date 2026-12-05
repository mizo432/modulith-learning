package undecided.association.relationshipMgmt.orgRole.internal.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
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
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationCommandImpl} の統合テストです。実 DB で更新の永続化と更新ルールを検証します。 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("OrganizationCommandの統合テスト")
class OrganizationCommandMediumTest {

  private static final LocalDateTime VALID_FROM = LocalDateTime.of(2026, 1, 1, 0, 0);

  @Autowired private OrganizationCommand organizationCommand;

  @Autowired private OrganizationRepository organizationRepository;

  @BeforeEach
  void setUp() {
    organizationRepository.deleteAll();
  }

  private Organization organization(SnowflakeId id, String code, String name, String status) {
    return new Organization(
        id, SnowflakeId.of(9000000001L), code, name, "DEPARTMENT", null, status, VALID_FROM);
  }

  @Test
  @DisplayName("組織を更新すると変更が永続化されること")
  void shouldPersistUpdatedOrganization() {
    SnowflakeId id = SnowflakeId.of(1000000001L);
    organizationRepository.save(organization(id, "ORG-M-001", "旧名称", "ACTIVE"));

    organizationCommand.update(id, organization(id, "ORG-M-001", "新名称", "ACTIVE"));

    Organization saved = organizationRepository.findById(id).orElseThrow();
    assertThat(saved.getName()).isEqualTo("新名称");
    assertThat(saved.getOrganizationCode()).isEqualTo("ORG-M-001");
  }

  @Test
  @DisplayName("INACTIVEの組織は更新できず、内容が変わらないこと（RL-AS-ORG-08）")
  void shouldRejectUpdateOfInactiveOrganization() {
    SnowflakeId id = SnowflakeId.of(1000000002L);
    organizationRepository.save(organization(id, "ORG-M-002", "廃止済み組織", "INACTIVE"));

    assertThatThrownBy(
            () -> organizationCommand.update(id, organization(id, "ORG-M-002", "新名称", "ACTIVE")))
        .isInstanceOf(IllegalStateException.class);

    Organization saved = organizationRepository.findById(id).orElseThrow();
    assertThat(saved.getName()).isEqualTo("廃止済み組織");
    assertThat(saved.getStatus()).isEqualTo("INACTIVE");
  }

  @Test
  @DisplayName("有効開始日が有効終了日より後の更新はできないこと（RL-AS-ORG-05）")
  void shouldRejectInvalidValidPeriod() {
    SnowflakeId id = SnowflakeId.of(1000000003L);
    organizationRepository.save(organization(id, "ORG-M-003", "対象組織", "ACTIVE"));
    Organization source = organization(id, "ORG-M-003", "対象組織", "ACTIVE");
    Organization invalid =
        new Organization(
            id,
            SnowflakeId.of(9000000001L),
            "ORG-M-003",
            "対象組織",
            "DEPARTMENT",
            null,
            "ACTIVE",
            LocalDateTime.of(2026, 3, 1, 0, 0));
    setValidTo(invalid, LocalDateTime.of(2026, 2, 1, 0, 0));

    assertThatThrownBy(() -> organizationCommand.update(id, invalid))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(source.getName()).isEqualTo("対象組織");
  }

  @Test
  @DisplayName("組織を無効化するとINACTIVEが永続化されること")
  void shouldPersistDeactivatedOrganization() {
    SnowflakeId id = SnowflakeId.of(1000000004L);
    organizationRepository.save(organization(id, "ORG-M-004", "対象組織", "ACTIVE"));

    organizationCommand.deactivate(id);

    Organization saved = organizationRepository.findById(id).orElseThrow();
    assertThat(saved.getStatus()).isEqualTo("INACTIVE");
    assertThat(saved.getName()).isEqualTo("対象組織");
  }

  @Test
  @DisplayName("既にINACTIVEの組織は無効化できないこと")
  void shouldRejectDeactivateOfInactiveOrganization() {
    SnowflakeId id = SnowflakeId.of(1000000005L);
    organizationRepository.save(organization(id, "ORG-M-005", "廃止済み組織", "INACTIVE"));

    assertThatThrownBy(() -> organizationCommand.deactivate(id))
        .isInstanceOf(IllegalStateException.class);
  }

  private void setValidTo(Organization organization, LocalDateTime validTo) {
    try {
      java.lang.reflect.Field field = Organization.class.getDeclaredField("validTo");
      field.setAccessible(true);
      field.set(organization, validTo);
    } catch (NoSuchFieldException | IllegalAccessException e) {
      throw new IllegalStateException(e);
    }
  }
}
