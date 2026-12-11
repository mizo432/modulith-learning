package undecided.agiloom.productDiscovery.internal;

import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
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
    return scrumTeamRepository
        .findById(scrumTeamId)
        .map(
            team ->
                Objects.equals(team.getPoEmployeeId(), employeeId)
                    || Objects.equals(team.getSmEmployeeId(), employeeId))
        .orElse(false);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isTeamMember(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    // メンバーリストに PO・SM が含まれていない登録もあるため、PO・SM は個別に判定する
    return scrumTeamRepository
        .findById(scrumTeamId)
        .map(
            team ->
                Objects.equals(team.getPoEmployeeId(), employeeId)
                    || Objects.equals(team.getSmEmployeeId(), employeeId)
                    || team.getMemberEmployeeIds().contains(employeeId))
        .orElse(false);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean isProductOwner(SnowflakeId scrumTeamId, SnowflakeId employeeId) {
    return scrumTeamRepository
        .findById(scrumTeamId)
        .map(team -> Objects.equals(team.getPoEmployeeId(), employeeId))
        .orElse(false);
  }
}
