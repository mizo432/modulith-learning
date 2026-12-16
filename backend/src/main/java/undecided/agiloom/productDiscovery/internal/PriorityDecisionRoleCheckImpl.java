package undecided.agiloom.productDiscovery.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link PriorityDecisionRoleCheck} の実装。プロダクトのスクラムチームの PO から役割を判定する。 */
@Service
class PriorityDecisionRoleCheckImpl implements PriorityDecisionRoleCheck {

  private final ProductTeamRoles productTeamRoles;

  PriorityDecisionRoleCheckImpl(
      ProductRepository productRepository, ScrumTeamRepository scrumTeamRepository) {
    this.productTeamRoles = new ProductTeamRoles(productRepository, scrumTeamRepository);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwner(SnowflakeId productId, SnowflakeId employeeId) {
    return productTeamRoles.anyTeamMatches(productId, team -> team.isProductOwner(employeeId));
  }
}
