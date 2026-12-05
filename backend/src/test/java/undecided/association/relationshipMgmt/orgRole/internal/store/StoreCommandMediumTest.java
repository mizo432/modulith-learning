package undecided.association.relationshipMgmt.orgRole.internal.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
@DisplayName("StoreCommandの統合テスト")
class StoreCommandMediumTest {

  private static final LocalDateTime VALID_FROM = LocalDateTime.of(2026, 4, 1, 0, 0);

  @Autowired private StoreCommand storeCommand;
  @Autowired private StoreRepository storeRepository;
  @Autowired private OrganizationRepository organizationRepository;

  @BeforeEach
  void setUp() {
    storeRepository.deleteAll();
    organizationRepository.deleteAll();
  }

  private void saveCompany(SnowflakeId companyId, String code, long partyId) {
    organizationRepository.save(
        new Organization(
            companyId,
            SnowflakeId.of(partyId),
            code,
            "会社",
            "COMPANY",
            null,
            "ACTIVE",
            VALID_FROM));
  }

  private Store store(SnowflakeId storeId, String name, SnowflakeId companyId) {
    return new Store(storeId, name, companyId, null, null, "ACTIVE", VALID_FROM);
  }

  @Test
  @DisplayName("店舗を登録すると永続化されること")
  void shouldPersistInsertedStore() {
    SnowflakeId companyId = SnowflakeId.of(1000000010L);
    saveCompany(companyId, "ORG-M-101", 9000000101L);
    SnowflakeId storeId = SnowflakeId.of(1000000101L);

    storeCommand.insert(store(storeId, "店舗A", companyId));

    Store saved = storeRepository.findById(storeId).orElseThrow();
    assertThat(saved.getName()).isEqualTo("店舗A");
    assertThat(saved.getCompanyId()).isEqualTo(companyId);
  }

  @Test
  @DisplayName("会社内で同じ店舗名は登録できないこと")
  void shouldRejectDuplicateNameInSameCompany() {
    SnowflakeId companyId = SnowflakeId.of(1000000011L);
    saveCompany(companyId, "ORG-M-102", 9000000102L);
    storeCommand.insert(store(SnowflakeId.of(1000000102L), "店舗A", companyId));

    assertThatThrownBy(
            () -> storeCommand.insert(store(SnowflakeId.of(1000000103L), "店舗A", companyId)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("別会社では同じ店舗名を登録できること")
  void shouldAllowSameNameInDifferentCompany() {
    SnowflakeId companyA = SnowflakeId.of(1000000012L);
    SnowflakeId companyB = SnowflakeId.of(1000000013L);
    saveCompany(companyA, "ORG-M-103", 9000000103L);
    saveCompany(companyB, "ORG-M-104", 9000000104L);
    storeCommand.insert(store(SnowflakeId.of(1000000104L), "店舗A", companyA));

    storeCommand.insert(store(SnowflakeId.of(1000000105L), "店舗A", companyB));

    assertThat(storeRepository.findById(SnowflakeId.of(1000000105L))).isPresent();
  }

  @Test
  @DisplayName("存在しない会社には店舗を登録できないこと")
  void shouldRejectStoreWithUnknownCompany() {
    assertThatThrownBy(
            () ->
                storeCommand.insert(
                    store(SnowflakeId.of(1000000106L), "店舗A", SnowflakeId.of(1000000099L))))
        .isInstanceOf(EntityNotFoundException.class);
  }
}
