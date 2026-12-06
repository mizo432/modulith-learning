package undecided.association.relationshipMgmt.personRole.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.association.relationshipMgmt.personRole.internal.repository.AffiliationRepository;
import undecided.association.relationshipMgmt.personRole.internal.repository.EmployeeRepository;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeNo;
import undecided.association.relationshipMgmt.personRole.spi.employees.FullName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SearchName;
import undecided.association.relationshipMgmt.personRole.spi.employees.SimpleEmployee;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link ChangeAffiliationCommandService} の統合テストです（UC-AS-PERSON-007）。 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("ChangeAffiliationCommandServiceの統合テスト")
class ChangeAffiliationCommandServiceMediumTest {

  private static final SnowflakeId EMPLOYEE_ID = SnowflakeId.of(4000000809L);
  private static final SnowflakeId CURRENT_AFFILIATION_ID = SnowflakeId.of(5000000809L);
  private static final SnowflakeId OLD_ORGANIZATION_ID = SnowflakeId.of(6000000801L);
  private static final SnowflakeId ACTIVE_ORGANIZATION_ID = SnowflakeId.of(6000000802L);
  private static final SnowflakeId INACTIVE_ORGANIZATION_ID = SnowflakeId.of(6000000803L);
  private static final LocalDateTime CURRENT_VALID_FROM = LocalDateTime.of(2026, 4, 1, 0, 0);

  @Autowired private ChangeAffiliationCommandService service;
  @Autowired private EmployeeRepository employeeRepository;
  @Autowired private AffiliationRepository affiliationRepository;
  @Autowired private EntityManager entityManager;
  @Autowired private TransactionTemplate transactionTemplate;
  @Autowired private Clock clock;

  @BeforeEach
  void setUp() {
    cleanUp();
    employeeRepository.save(
        SimpleEmployee.create(
            EMPLOYEE_ID,
            EmployeeNo.of("0000000809"),
            SearchName.of("田中太郎"),
            FullName.of("田中太郎"),
            null));
    affiliationRepository.save(
        Affiliation.startPrimary(
            CURRENT_AFFILIATION_ID, EMPLOYEE_ID, OLD_ORGANIZATION_ID, "一般", CURRENT_VALID_FROM));
    transactionTemplate.executeWithoutResult(
        status -> {
          entityManager.persist(organization(ACTIVE_ORGANIZATION_ID, 7000000802L, "ORG809A", "ACTIVE"));
          entityManager.persist(organization(INACTIVE_ORGANIZATION_ID, 7000000803L, "ORG809I", "INACTIVE"));
        });
  }

  @AfterEach
  void tearDown() {
    cleanUp();
  }

  private void cleanUp() {
    affiliationRepository.deleteAll();
    employeeRepository.deleteById(EMPLOYEE_ID);
    transactionTemplate.executeWithoutResult(
        status ->
            entityManager
                .createQuery("delete from Organization o where o.organizationId in :ids")
                .setParameter("ids", List.of(ACTIVE_ORGANIZATION_ID, INACTIVE_ORGANIZATION_ID))
                .executeUpdate());
  }

  private Organization organization(
      SnowflakeId id, long partyId, String code, String status) {
    return new Organization(
        id,
        SnowflakeId.of(partyId),
        code,
        "組織" + code,
        "DEPARTMENT",
        null,
        status,
        LocalDateTime.of(2026, 1, 1, 0, 0));
  }

  @Test
  @DisplayName("旧所属の有効終了日と新しい主所属が永続化されること")
  void shouldPersistClosedCurrentAndNewPrimary() {
    LocalDate validFrom = LocalDate.now(clock).plusDays(7);

    SnowflakeId newAffiliationId =
        service.change(EMPLOYEE_ID, ACTIVE_ORGANIZATION_ID, "課長", validFrom);

    Affiliation closed = affiliationRepository.findById(CURRENT_AFFILIATION_ID).orElseThrow();
    assertThat(closed.getValidTo()).isEqualTo(validFrom.atStartOfDay());
    Affiliation created = affiliationRepository.findById(newAffiliationId).orElseThrow();
    assertThat(created.getEmployeeId()).isEqualTo(EMPLOYEE_ID);
    assertThat(created.getOrganizationId()).isEqualTo(ACTIVE_ORGANIZATION_ID);
    assertThat(created.getPosition()).isEqualTo("課長");
    assertThat(created.isPrimary()).isTrue();
    assertThat(created.getValidFrom()).isEqualTo(validFrom.atStartOfDay());
    assertThat(created.getValidTo()).isNull();
  }

  @Test
  @DisplayName("無効な組織への変更は拒否され、所属は変わらないこと")
  void shouldRejectInactiveOrganizationAndKeepAffiliations() {
    LocalDate validFrom = LocalDate.now(clock).plusDays(7);

    assertThatThrownBy(
            () -> service.change(EMPLOYEE_ID, INACTIVE_ORGANIZATION_ID, null, validFrom))
        .isInstanceOf(IllegalArgumentException.class);

    assertThat(affiliationRepository.findAll())
        .singleElement()
        .satisfies(
            affiliation -> {
              assertThat(affiliation.getAffiliationId()).isEqualTo(CURRENT_AFFILIATION_ID);
              assertThat(affiliation.getValidTo()).isNull();
            });
  }
}
