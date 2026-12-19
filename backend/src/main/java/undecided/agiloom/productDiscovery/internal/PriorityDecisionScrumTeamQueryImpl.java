package undecided.agiloom.productDiscovery.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionScrumTeamQuery;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link PriorityDecisionScrumTeamQuery} の実装。チームが属するプロダクトの ID だけを返し、チームやプロダクトそのものは
 * priorityDecision に渡さない。
 */
@Service
@Transactional(readOnly = true)
class PriorityDecisionScrumTeamQueryImpl implements PriorityDecisionScrumTeamQuery {

  private final ScrumTeamRepository scrumTeamRepository;

  PriorityDecisionScrumTeamQueryImpl(ScrumTeamRepository scrumTeamRepository) {
    this.scrumTeamRepository = scrumTeamRepository;
  }

  @Override
  public Optional<SnowflakeId> findProductId(SnowflakeId scrumTeamId) {
    return scrumTeamRepository.findById(scrumTeamId).map(team -> team.getProduct().getId());
  }
}
