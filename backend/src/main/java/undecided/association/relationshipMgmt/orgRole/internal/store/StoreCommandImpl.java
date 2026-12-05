package undecided.association.relationshipMgmt.orgRole.internal.store;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import undecided.association.relationshipMgmt.orgRole.internal.organization.OrganizationRepository;
import undecided.association.relationshipMgmt.orgRole.spi.Store;

/** 店舗情報の変更（Command）を担当するサービスクラスです。 */
@RequiredArgsConstructor
@Service
public class StoreCommandImpl implements StoreCommand {

  private final StoreRepository storeRepository;
  private final OrganizationRepository organizationRepository;

  @Override
  public void insert(Store store) {
    // RL-AS-ORG-04: 必須項目入力チェック
    if (store.getName() == null || store.getName().isEmpty()) {
      throw new IllegalArgumentException("name is required");
    }
    if (store.getCompanyId() == null || store.getCompanyId().isEmpty()) {
      throw new IllegalArgumentException("companyId is required");
    }
    if (store.getStatus() == null || store.getStatus().isEmpty()) {
      throw new IllegalArgumentException("status is required");
    }
    if (store.getValidFrom() == null) {
      throw new IllegalArgumentException("validFrom is required");
    }
    organizationRepository
        .findById(store.getCompanyId())
        .orElseThrow(
            () -> new EntityNotFoundException("Organization not found: " + store.getCompanyId()));
    // RL-AS-ORG-03: 店舗コード一意性は、会社内での店舗名の一意として実装する（2026-12-05 決定）
    if (storeRepository.existsByCompanyIdAndName(store.getCompanyId(), store.getName())) {
      throw new IllegalStateException(
          "Store name already exists in the company: " + store.getName());
    }
    storeRepository.save(store);
  }
}
