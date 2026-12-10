package undecided.agiloom.productDiscovery.internal;

import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link ScrumTeamRoleCheck} の実装（UC-SR-001 制約3）。 */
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
}
