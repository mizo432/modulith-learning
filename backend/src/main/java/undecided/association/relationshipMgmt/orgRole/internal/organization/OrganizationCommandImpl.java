package undecided.association.relationshipMgmt.orgRole.internal.organization;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationCommand} の実装クラスです。 */
@RequiredArgsConstructor
@Service
public class OrganizationCommandImpl implements OrganizationCommand {

  /** 廃止された組織を表す状態コードです（RL-AS-ORG-08）。 */
  private static final String STATUS_INACTIVE = "INACTIVE";

  private final OrganizationRepository repository;

  @Override
  public void update(SnowflakeId organizationId, Organization organization) {
    Organization current =
        repository
            .findById(organizationId)
            .orElseThrow(
                () -> new EntityNotFoundException("Organization not found: " + organizationId));
    if (STATUS_INACTIVE.equals(current.getStatus())) {
      throw new IllegalStateException(
          "Organization is inactive (abolished) and cannot be updated: " + organizationId);
    }
    repository.save(current.update(organization));
  }

  @Override
  public void deactivate(SnowflakeId organizationId) {
    Organization current =
        repository
            .findById(organizationId)
            .orElseThrow(
                () -> new EntityNotFoundException("Organization not found: " + organizationId));
    if (STATUS_INACTIVE.equals(current.getStatus())) {
      throw new IllegalStateException("Organization is already inactive: " + organizationId);
    }
    repository.save(current.deactivate());
  }
}
