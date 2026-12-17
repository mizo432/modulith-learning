package undecided.agiloom.requirementBacklog.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link PriorityDecisionBacklogItemQuery} の実装（UC-PR-004 価値を評価する）。バックログアイテムの所属チームの ID だけを返し、
 * バックログアイテムそのものは priorityDecision に渡さない。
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
}
