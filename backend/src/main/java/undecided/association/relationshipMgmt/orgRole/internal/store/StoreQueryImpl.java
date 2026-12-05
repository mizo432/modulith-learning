package undecided.association.relationshipMgmt.orgRole.internal.store;

import com.github.mizo432.shared.common.primitive.Lists2;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import undecided.association.relationshipMgmt.orgRole.internal.organization.OrganizationRepository;
import undecided.association.relationshipMgmt.orgRole.spi.Store;
import undecided.association.relationshipMgmt.orgRole.spi.StoreQuery;

@Service
@RequiredArgsConstructor
public class StoreQueryImpl implements StoreQuery {
  private final StoreRepository storeRepository;
  private final OrganizationRepository organizationRepository;

  @Override
  public List<Store> findAll() {
    return Lists2.newArrayList(storeRepository.findAll());
  }

  @Override
  public List<Store> findByCompanyCode(String companyCode) {
    return organizationRepository
        .findByOrganizationCode(companyCode)
        .map(organization -> storeRepository.findByCompanyId(organization.getOrganizationId()))
        .orElseGet(List::of);
  }
}
