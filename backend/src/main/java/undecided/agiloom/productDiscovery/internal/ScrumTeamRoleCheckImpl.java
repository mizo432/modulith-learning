package undecided.agiloom.productDiscovery.internal;

import java.util.function.Predicate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link ScrumTeamRoleCheck} の実装（UC-SR-001 制約3、UC-SR-002 SR-02 制約1、UC-SR-008 制約2）。 */
@Service
class ScrumTeamRoleCheckImpl implements ScrumTeamRoleCheck {

  private final ScrumTeamRepository scrumTeamRepository;

  ScrumTeamRoleCheckImpl(ScrumTeamRepository scrumTeamRepository) {
    this.scrumTeamRepository = scrumTeamRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwnerOrScrumMaster(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    return teamMatches(
        scrumTeamId, team -> team.isProductOwner(employeeId) || team.isScrumMaster(employeeId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isTeamMember(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    // メンバーリストに PO・SM が含まれていない登録もあるため、PO・SM は個別に判定する
    return teamMatches(
        scrumTeamId,
        team ->
            team.isProductOwner(employeeId)
                || team.isScrumMaster(employeeId)
                || team.hasMember(employeeId));
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwner(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    return teamMatches(scrumTeamId, team -> team.isProductOwner(employeeId));
  }

  /** チームが存在し、条件を満たすかを返す。チームが存在しない場合は false。 */
  private boolean teamMatches(SnowflakeId scrumTeamId, Predicate<ScrumTeam> condition) {
    return scrumTeamRepository.findById(scrumTeamId).map(condition::test).orElse(false);
  }
}
