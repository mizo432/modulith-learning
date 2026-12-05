package undecided.association.relationshipMgmt.orgRole.internal.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.orgRole.internal.organization.OrganizationRepository;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.association.relationshipMgmt.orgRole.spi.Store;
import undecided.supporting.snowflake.SnowflakeId;

@ExtendWith(MockitoExtension.class)
@DisplayName("StoreCommandImplの単体テスト")
class StoreCommandImplTest {

  private static final SnowflakeId COMPANY_ID = SnowflakeId.of(10L);
  private static final LocalDateTime VALID_FROM = LocalDateTime.of(2026, 4, 1, 0, 0);

  @Mock private StoreRepository storeRepository;
  @Mock private OrganizationRepository organizationRepository;

  private StoreCommand storeCommand;

  @BeforeEach
  void setUp() {
    storeCommand = new StoreCommandImpl(storeRepository, organizationRepository);
  }

  private Store store(String name, SnowflakeId companyId, String status, LocalDateTime validFrom) {
    return new Store(SnowflakeId.of(1L), name, companyId, null, null, status, validFrom);
  }

  private Organization company() {
    return new Organization(
        COMPANY_ID,
        SnowflakeId.of(99L),
        "ORG-010",
        "会社",
        "COMPANY",
        null,
        "ACTIVE",
        VALID_FROM);
  }

  @Nested
  @DisplayName("insertメソッドのテスト")
  class InsertMethodTest {

    @Test
    @DisplayName("検証を通過した店舗を保存すること")
    void shouldSaveStoreWhenValid() {
      Store store = store("店舗A", COMPANY_ID, "ACTIVE", VALID_FROM);
      when(organizationRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company()));
      when(storeRepository.existsByCompanyIdAndName(COMPANY_ID, "店舗A")).thenReturn(false);

      storeCommand.insert(store);

      verify(storeRepository).save(store);
    }

    @Test
    @DisplayName("店舗名が未入力の場合はIllegalArgumentExceptionになり保存しないこと")
    void shouldRejectStoreWithoutName() {
      Store store = store("", COMPANY_ID, "ACTIVE", VALID_FROM);

      assertThatThrownBy(() -> storeCommand.insert(store))
          .isInstanceOf(IllegalArgumentException.class);
      verify(storeRepository, never()).save(any());
    }

    @Test
    @DisplayName("所属会社が存在しない場合はEntityNotFoundExceptionになり保存しないこと")
    void shouldRejectStoreWithUnknownCompany() {
      Store store = store("店舗A", COMPANY_ID, "ACTIVE", VALID_FROM);
      when(organizationRepository.findById(COMPANY_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> storeCommand.insert(store))
          .isInstanceOf(EntityNotFoundException.class);
      verify(storeRepository, never()).save(any());
    }

    @Test
    @DisplayName("会社内で同じ店舗名が既にある場合はIllegalStateExceptionになり保存しないこと")
    void shouldRejectStoreWithDuplicateNameInCompany() {
      Store store = store("店舗A", COMPANY_ID, "ACTIVE", VALID_FROM);
      when(organizationRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company()));
      when(storeRepository.existsByCompanyIdAndName(COMPANY_ID, "店舗A")).thenReturn(true);

      assertThatThrownBy(() -> storeCommand.insert(store))
          .isInstanceOf(IllegalStateException.class);
      verify(storeRepository, never()).save(any());
    }
  }
}
