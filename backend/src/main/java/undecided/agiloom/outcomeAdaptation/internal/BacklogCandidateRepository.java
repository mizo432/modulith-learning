package undecided.agiloom.outcomeAdaptation.internal;

import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ候補（INF-SR-07）のリポジトリ。 */
interface BacklogCandidateRepository extends CrudRepository<BacklogCandidate, SnowflakeId> {}
