package undecided.agiloom.outcomeAdaptation.internal;

import java.util.Optional;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

interface SprintReviewRepository extends CrudRepository<SprintReview, SnowflakeId> {

  Optional<SprintReview> findBySprintId(SnowflakeId sprintId);

  boolean existsBySprintId(SnowflakeId sprintId);
}
