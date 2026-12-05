package undecided.association.relationshipMgmt.orgRole.internal.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.orgRole.internal.organization.OrganizationRepository;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.association.relationshipMgmt.orgRole.spi.Store;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
class StoreQueryMediumTest {

  @Autowired private StoreRepository storeRepository;
  @Autowired private OrganizationRepository organizationRepository;
  @Autowired private StoreQueryImpl query;

  private Organization saveCompany(long id, long partyId, String code) {
    return organizationRepository.save(
        new Organization(
            SnowflakeId.of(id),
            SnowflakeId.of(partyId),
            code,
            "会社" + id,
            "COMPANY",
            null,
            "ACTIVE",
            LocalDateTime.of(2026, 1, 1, 0, 0)));
  }

  private Store saveStore(long id, String name, long companyId) {
    return storeRepository.save(
        new Store(
            SnowflakeId.of(id),
            name,
            SnowflakeId.of(companyId),
            null,
            null,
            "ACTIVE",
            LocalDateTime.of(2026, 1, 1, 0, 0)));
  }

  @Test
  void findAllReturnsPersistedStores() {
    saveCompany(201L, 9000000201L, "ORG-QM-201");
    saveStore(1L, "店舗QM-A", 201L);

    assertThat(query.findAll()).extracting(Store::getName).contains("店舗QM-A");
  }

  @Test
  void findByCompanyCodeReturnsOnlyThatCompanysStores() {
    saveCompany(202L, 9000000202L, "ORG-QM-202");
    saveCompany(203L, 9000000203L, "ORG-QM-203");
    saveStore(2L, "店舗QM-B", 202L);
    saveStore(3L, "店舗QM-C", 203L);

    assertThat(query.findByCompanyCode("ORG-QM-202"))
        .extracting(Store::getName)
        .containsExactly("店舗QM-B");
  }

  @Test
  void findByCompanyCodeWithUnknownCodeReturnsEmpty() {
    assertThat(query.findByCompanyCode("ORG-QM-UNKNOWN")).isEmpty();
  }
}
