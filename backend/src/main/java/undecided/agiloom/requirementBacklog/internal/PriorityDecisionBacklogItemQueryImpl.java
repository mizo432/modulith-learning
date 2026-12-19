package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link PriorityDecisionBacklogItemQuery} の実装（どの UC が使うかはポートに書く）。バックログアイテムの ID と所属チームの ID
 * だけを返し、バックログアイテムそのものは priorityDecision に渡さない。
 */
@Service
@Transactional(readOnly = true)
class PriorityDecisionBacklogItemQueryImpl implements PriorityDecisionBacklogItemQuery {

  private final BacklogItemRepository backlogItemRepository;

  PriorityDecisionBacklogItemQueryImpl(BacklogItemRepository backlogItemRepository) {
    this.backlogItemRepository = backlogItemRepository;
  }

  @Override
  public Optional<SnowflakeId> findScrumTeamId(SnowflakeId backlogItemId) {
    return backlogItemRepository.findById(backlogItemId).map(BacklogItem::getScrumTeamId);
  }

  @Override
  public List<SnowflakeId> findBacklogItemIdsToPrioritize(SnowflakeId scrumTeamId) {
    return backlogItemRepository
        .findByScrumTeamIdAndStatusNot(scrumTeamId, BacklogItemStatus.DONE)
        .stream()
        .map(BacklogItem::getId)
        .sorted()
        .toList();
  }
}
