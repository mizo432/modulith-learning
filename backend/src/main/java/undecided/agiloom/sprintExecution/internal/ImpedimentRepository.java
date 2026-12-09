package undecided.agiloom.sprintExecution.internal;

import java.util.List;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.supporting.snowflake.SnowflakeId;

public interface ImpedimentRepository extends CrudRepository<Impediment, SnowflakeId>, PagingAndSortingRepository<Impediment, SnowflakeId> {

    List<Impediment> findBySprintId(SnowflakeId sprintId);

    List<Impediment> findBySprintIdAndStatus(SnowflakeId sprintId, ImpedimentStatus status);

    /** スプリントの未削除の障害を登録日時・IDの昇順で返す（UC-SP-011）。 */
    List<Impediment> findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(SnowflakeId sprintId);
}
