package undecided.agiloom.outcomeAdaptation.internal;

import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.supporting.snowflake.SnowflakeId;

interface ReviewFeedbackRepository extends CrudRepository<ReviewFeedback, SnowflakeId> {}
