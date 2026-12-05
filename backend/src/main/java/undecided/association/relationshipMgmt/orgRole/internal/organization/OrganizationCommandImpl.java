package undecided.association.relationshipMgmt.orgRole.internal.organization;

import jakarta.persistence.EntityNotFoundException;
import java.util.HashSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;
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

  @Override
  public void changeParent(
      SnowflakeId organizationId, @Nullable SnowflakeId newParentOrganizationId) {
    Organization current =
        repository
            .findById(organizationId)
            .orElseThrow(
                () -> new EntityNotFoundException("Organization not found: " + organizationId));
    if (STATUS_INACTIVE.equals(current.getStatus())) {
      throw new IllegalStateException(
          "Organization is inactive (abolished) and cannot change its parent: " + organizationId);
    }
    if (newParentOrganizationId != null) {
      if (newParentOrganizationId.equals(organizationId)) {
        throw new IllegalStateException(
            "Organization cannot be its own parent: " + organizationId);
      }
      Organization parent =
          repository
              .findById(newParentOrganizationId)
              .orElseThrow(
                  () ->
                      new EntityNotFoundException(
                          "Parent organization not found: " + newParentOrganizationId));
      if (STATUS_INACTIVE.equals(parent.getStatus())) {
        throw new IllegalStateException(
            "Parent organization is inactive: " + newParentOrganizationId);
      }
      Set<SnowflakeId> visited = new HashSet<>();
      SnowflakeId cursor = parent.getParentOrganizationId();
      while (cursor != null && !SnowflakeId.EMPTY.equals(cursor) && visited.add(cursor)) {
        if (cursor.equals(organizationId)) {
          throw new IllegalStateException(
              "Changing the parent would create a cycle in the organization hierarchy: "
                  + organizationId);
        }
        cursor =
            repository.findById(cursor).map(Organization::getParentOrganizationId).orElse(null);
      }
    }
    repository.save(current.changeParent(newParentOrganizationId));
  }
}
