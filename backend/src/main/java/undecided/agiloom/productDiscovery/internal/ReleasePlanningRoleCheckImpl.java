package undecided.agiloom.productDiscovery.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link ReleasePlanningRoleCheck} の実装（UC-AD-001 関連アクター ACT-02 PO・ACT-04 開発チーム）。 */
@Service
class ReleasePlanningRoleCheckImpl implements ReleasePlanningRoleCheck {

  private final ProductRepository productRepository;
  private final ScrumTeamRepository scrumTeamRepository;

  ReleasePlanningRoleCheckImpl(
      ProductRepository productRepository, ScrumTeamRepository scrumTeamRepository) {
    this.productRepository = productRepository;
    this.scrumTeamRepository = scrumTeamRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwnerOrDeveloper(SnowflakeId productId, SnowflakeId employeeId) {
    if (productRepository.findByIdAndDeletedAtIsNull(productId).isEmpty()) {
      return false;
    }
    return scrumTeamRepository.findByProductId(productId).stream()
        .anyMatch(team -> team.isProductOwner(employeeId) || isDeveloper(team, employeeId));
  }

  /**
   * 開発者は、メンバーに含まれ PO でも SM でもない従業員とする（UC-SR-006 の開発者と同じ定義）。SM は UC-AD-001 のアクターでない
   * （ACT-03）ため、メンバーとして登録されていても開発者とみなさない。
   */
  private static boolean isDeveloper(ScrumTeam team, SnowflakeId employeeId) {
    return team.hasMember(employeeId)
        && !team.isProductOwner(employeeId)
        && !team.isScrumMaster(employeeId);
  }
}
