package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeHistory;
import undecided.supporting.snowflake.SnowflakeId;

interface BacklogItemChangeHistoryRepository
    extends JpaRepository<BacklogItemChangeHistory, SnowflakeId> {

  @Query(
      "SELECT h FROM BacklogItemChangeHistory h WHERE h.backlogItemId = :backlogItemId"
          + " ORDER BY h.occurredAt DESC, h.id DESC")
  List<BacklogItemChangeHistory> findByBacklogItemId(
      @Param("backlogItemId") SnowflakeId backlogItemId);
}
