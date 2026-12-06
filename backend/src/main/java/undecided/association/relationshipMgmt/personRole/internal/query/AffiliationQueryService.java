package undecided.association.relationshipMgmt.personRole.internal.query;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.personRole.internal.repository.AffiliationRepository;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.association.relationshipMgmt.personRole.spi.AffiliationQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link AffiliationQuery} の実装クラスです。 */
@Service
public class AffiliationQueryService implements AffiliationQuery {

  private final AffiliationRepository affiliationRepository;

  public AffiliationQueryService(AffiliationRepository affiliationRepository) {
    this.affiliationRepository = affiliationRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public List<Affiliation> findByOrganizationId(SnowflakeId organizationId) {
    return affiliationRepository.findByOrganizationId(organizationId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<Affiliation> findByEmployeeId(SnowflakeId employeeId) {
    return affiliationRepository.findByEmployeeId(employeeId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<Affiliation> findHistoryByEmployeeId(SnowflakeId employeeId) {
    return affiliationRepository.findByEmployeeIdAndIsPrimaryTrue(employeeId).stream()
        .sorted(
            Comparator.comparing(Affiliation::getValidFrom, Comparator.reverseOrder())
                .thenComparing(
                    affiliation -> affiliation.getAffiliationId().value(),
                    Comparator.reverseOrder()))
        .toList();
  }
}
