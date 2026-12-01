package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriterion;
import undecided.supporting.snowflake.SnowflakeId;

interface AcceptanceCriterionRepository extends JpaRepository<AcceptanceCriterion, SnowflakeId> {

  @Query(
      "SELECT a FROM AcceptanceCriterion a WHERE a.backlogItemId = :backlogItemId"
          + " ORDER BY a.createdAt ASC, a.id ASC")
  List<AcceptanceCriterion> findByBacklogItemId(
      @Param("backlogItemId") SnowflakeId backlogItemId);
}
