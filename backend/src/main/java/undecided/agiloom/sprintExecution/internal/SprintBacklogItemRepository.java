package undecided.agiloom.sprintExecution.internal;

import java.util.List;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

public interface SprintBacklogItemRepository extends CrudRepository<SprintBacklogItem, SnowflakeId>, PagingAndSortingRepository<SprintBacklogItem, SnowflakeId> {

    List<SprintBacklogItem> findBySprintId(SnowflakeId sprintId);

    List<SprintBacklogItem> findBySprintIdAndStatus(SnowflakeId sprintId, TaskStatus status);

    /** スプリントの未削除の項目を登録日時・IDの昇順で返す（UC-SP-014）。 */
    List<SprintBacklogItem> findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(SnowflakeId sprintId);

    /** スプリントの未削除の項目に、指定した User Story（バックログ項目）があるかを返す（UC-SP-023）。 */
    boolean existsBySprintIdAndBacklogItemIdAndDeletedAtIsNull(SnowflakeId sprintId, SnowflakeId backlogItemId);
}
