package undecided.association.relationshipMgmt.orgRole.internal.organization;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationQuery;
import undecided.association.relationshipMgmt.personRole.spi.OrganizationAvailability;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationAvailability} の実装です（RL-AS-PERSON-06）。 */
@Service
@RequiredArgsConstructor
class OrganizationAvailabilityImpl implements OrganizationAvailability {

  private final OrganizationQuery organizationQuery;

  @Override
  @Transactional(readOnly = true)
  public boolean isActive(SnowflakeId organizationId) {
    return organizationQuery.findById(organizationId).map(Organization::isActive).orElse(false);
  }
}
