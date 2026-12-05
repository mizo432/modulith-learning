package undecided.association.relationshipMgmt.orgRole.internal.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.orgRole.internal.organization.OrganizationRepository;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.association.relationshipMgmt.orgRole.spi.Store;
import undecided.supporting.snowflake.SnowflakeId;

@ExtendWith(MockitoExtension.class)
class StoreQueryImplTest {

  @Mock private StoreRepository storeRepository;
  @Mock private OrganizationRepository organizationRepository;

  private StoreQueryImpl query;

  @BeforeEach
  void setUp() {
    query = new StoreQueryImpl(storeRepository, organizationRepository);
  }

  private Store store(long id, String name, long companyId) {
    return new Store(
        SnowflakeId.of(id),
        name,
        SnowflakeId.of(companyId),
        null,
        null,
        "ACTIVE",
        LocalDateTime.of(2026, 1, 1, 0, 0));
  }

  private Organization organization(long id, String code) {
    return new Organization(
        SnowflakeId.of(id),
        SnowflakeId.of(9000000000L + id),
        code,
        "会社" + id,
        "COMPANY",
        null,
        "ACTIVE",
        LocalDateTime.of(2026, 1, 1, 0, 0));
  }

  @Test
  void findAllReturnsAllStores() {
    when(storeRepository.findAll())
        .thenReturn(List.of(store(1L, "店舗A", 101L), store(2L, "店舗B", 102L)));

    assertThat(query.findAll()).extracting(Store::getName).containsExactly("店舗A", "店舗B");
  }

  @Test
  void findByCompanyCodeReturnsStoresOfThatCompany() {
    when(organizationRepository.findByOrganizationCode("ORG-Q-101"))
        .thenReturn(Optional.of(organization(101L, "ORG-Q-101")));
    when(storeRepository.findByCompanyId(SnowflakeId.of(101L)))
        .thenReturn(List.of(store(1L, "店舗A", 101L)));

    assertThat(query.findByCompanyCode("ORG-Q-101"))
        .extracting(Store::getName)
        .containsExactly("店舗A");
  }

  @Test
  void findByCompanyCodeWithUnknownCodeReturnsEmpty() {
    when(organizationRepository.findByOrganizationCode("UNKNOWN")).thenReturn(Optional.empty());

    assertThat(query.findByCompanyCode("UNKNOWN")).isEmpty();
  }
}
