package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

interface BacklogItemRepository
    extends CrudRepository<BacklogItem, SnowflakeId>, PagingAndSortingRepository<BacklogItem, SnowflakeId> {

  List<BacklogItem> findByScrumTeamId(SnowflakeId scrumTeamId);

  List<BacklogItem> findByScrumTeamIdAndStatus(SnowflakeId scrumTeamId, BacklogItemStatus status);

  /** チームの、指定した状態以外のバックログアイテムを返す。除外は DB の条件で行い、その状態の行は取得しない。 */
  List<BacklogItem> findByScrumTeamIdAndStatusNot(
      SnowflakeId scrumTeamId, BacklogItemStatus excludedStatus);

  List<BacklogItem> findByParentItemId(SnowflakeId parentItemId);

  List<BacklogItem> findBySprintId(SnowflakeId sprintId);
}
