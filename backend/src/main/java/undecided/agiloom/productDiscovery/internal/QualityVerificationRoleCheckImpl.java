package undecided.agiloom.productDiscovery.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.qualityVerification.spi.QualityVerificationRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link QualityVerificationRoleCheck} の実装。指定したチームの SM・開発者から役割を判定する。開発者の定義は
 * {@link ProductTeamRoles#isDeveloper} に従う。
 */
@Service
class QualityVerificationRoleCheckImpl implements QualityVerificationRoleCheck {

  private final ProductTeamRoles productTeamRoles;

  QualityVerificationRoleCheckImpl(
      ProductRepository productRepository, ScrumTeamRepository scrumTeamRepository) {
    this.productTeamRoles = new ProductTeamRoles(productRepository, scrumTeamRepository);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isScrumMasterOrDeveloperOfTeam(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    return productTeamRoles.teamMatches(
        scrumTeamId,
        team -> team.isScrumMaster(employeeId) || ProductTeamRoles.isDeveloper(team, employeeId));
  }
}
