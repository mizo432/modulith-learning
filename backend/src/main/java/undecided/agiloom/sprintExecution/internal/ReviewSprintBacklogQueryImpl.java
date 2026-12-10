package undecided.agiloom.sprintExecution.internal;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogQuery;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link ReviewSprintBacklogQuery} の実装（UC-SR-002 基本フロー4・制約2・3）。
 *
 * <p>Definition of Done の概念はまだないため、完了（DONE）の項目を DoD を満たした項目として扱う。
 * 論理削除済みの項目は Sprint Backlog に含めない。
 */
@Service
class ReviewSprintBacklogQueryImpl implements ReviewSprintBacklogQuery {

  private final SprintBacklogItemRepository sprintBacklogItemRepository;

  ReviewSprintBacklogQueryImpl(SprintBacklogItemRepository sprintBacklogItemRepository) {
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public List<ReviewSprintBacklogItem> findBySprintId(SnowflakeId sprintId) {
    return sprintBacklogItemRepository
        .findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(sprintId)
        .stream()
        .map(item -> new ReviewSprintBacklogItem(item.getId(), item.getStatus() == TaskStatus.DONE))
        .toList();
  }
}
