package undecided.agiloom.productDiscovery.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link PriorityDecisionRoleCheck} の実装。プロダクトのスクラムチーム、または指定したチームの PO・開発者から役割を判定する。開発者の
 * 定義は {@link ProductTeamRoles#isDeveloper} に従う。
 */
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

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwnerOfTeam(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    return productTeamRoles.teamMatches(scrumTeamId, team -> team.isProductOwner(employeeId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwnerOrDeveloperOfTeam(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    return productTeamRoles.teamMatches(
        scrumTeamId,
        team -> team.isProductOwner(employeeId) || ProductTeamRoles.isDeveloper(team, employeeId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isDeveloperOfTeam(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    return productTeamRoles.teamMatches(
        scrumTeamId, team -> ProductTeamRoles.isDeveloper(team, employeeId));
  }
}
