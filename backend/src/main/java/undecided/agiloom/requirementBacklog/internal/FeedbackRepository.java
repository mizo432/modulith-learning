package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

interface FeedbackRepository extends JpaRepository<Feedback, SnowflakeId> {

  @Query("SELECT f FROM Feedback f WHERE f.scrumTeamId = :scrumTeamId ORDER BY f.createdAt DESC")
  List<Feedback> findByScrumTeamId(@Param("scrumTeamId") SnowflakeId scrumTeamId);
}
