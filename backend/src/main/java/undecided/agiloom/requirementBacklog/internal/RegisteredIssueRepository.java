package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.supporting.snowflake.SnowflakeId;

interface RegisteredIssueRepository extends JpaRepository<RegisteredIssue, SnowflakeId> {

  @Query(
      "SELECT i FROM RegisteredIssue i WHERE i.scrumTeamId = :scrumTeamId ORDER BY i.createdAt DESC")
  List<RegisteredIssue> findByScrumTeamId(@Param("scrumTeamId") SnowflakeId scrumTeamId);
}
