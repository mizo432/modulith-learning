package undecided.agiloom.productDiscovery.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link ReleasePlanningRoleCheck} の実装。プロダクトのスクラムチームの PO・SM・メンバーから役割を判定する。 */
@Service
class ReleasePlanningRoleCheckImpl implements ReleasePlanningRoleCheck {

  private final ProductTeamRoles productTeamRoles;

  ReleasePlanningRoleCheckImpl(
      ProductRepository productRepository, ScrumTeamRepository scrumTeamRepository) {
    this.productTeamRoles = new ProductTeamRoles(productRepository, scrumTeamRepository);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwnerOrDeveloper(SnowflakeId productId, SnowflakeId employeeId) {
    return productTeamRoles.anyTeamMatches(
        productId,
        team -> team.isProductOwner(employeeId) || ProductTeamRoles.isDeveloper(team, employeeId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isDeveloper(SnowflakeId productId, SnowflakeId employeeId) {
    return productTeamRoles.anyTeamMatches(
        productId, team -> ProductTeamRoles.isDeveloper(team, employeeId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwner(SnowflakeId productId, SnowflakeId employeeId) {
    return productTeamRoles.anyTeamMatches(productId, team -> team.isProductOwner(employeeId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isScrumMasterOrDeveloper(SnowflakeId productId, SnowflakeId employeeId) {
    return productTeamRoles.anyTeamMatches(
        productId,
        team -> team.isScrumMaster(employeeId) || ProductTeamRoles.isDeveloper(team, employeeId));
  }
}
