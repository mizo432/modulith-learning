package undecided.agiloom.productDiscovery.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeam;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeamQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link ReviewScrumTeamQuery} の実装（UC-SR-003 制約1・2）。 */
@Service
class ReviewScrumTeamQueryImpl implements ReviewScrumTeamQuery {

  private final ScrumTeamRepository scrumTeamRepository;

  ReviewScrumTeamQueryImpl(ScrumTeamRepository scrumTeamRepository) {
    this.scrumTeamRepository = scrumTeamRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<ReviewScrumTeam> findById(SnowflakeId scrumTeamId) {
    return scrumTeamRepository
        .findById(scrumTeamId)
        .map(
            team ->
                new ReviewScrumTeam(
                    team.getId(),
                    team.getPoEmployeeId(),
                    team.getSmEmployeeId(),
                    team.getMemberEmployeeIds()));
  }
}
