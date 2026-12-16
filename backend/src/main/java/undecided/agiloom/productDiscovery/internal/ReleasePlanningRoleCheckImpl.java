package undecided.agiloom.productDiscovery.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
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
        productId, team -> team.isProductOwner(employeeId) || isTeamDeveloper(team, employeeId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isDeveloper(SnowflakeId productId, SnowflakeId employeeId) {
    return productTeamRoles.anyTeamMatches(productId, team -> isTeamDeveloper(team, employeeId));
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
        productId, team -> team.isScrumMaster(employeeId) || isTeamDeveloper(team, employeeId));
  }

  /**
   * 開発者は、メンバーに含まれ PO でも SM でもない従業員とする（UC-SR-006 の開発者と同じ定義）。SM は UC-AD-001 のアクターでない
   * （ACT-03）ため、メンバーとして登録されていても開発者とみなさない。
   */
  private static boolean isTeamDeveloper(ScrumTeam team, SnowflakeId employeeId) {
    return team.hasMember(employeeId)
        && !team.isProductOwner(employeeId)
        && !team.isScrumMaster(employeeId);
  }
}
