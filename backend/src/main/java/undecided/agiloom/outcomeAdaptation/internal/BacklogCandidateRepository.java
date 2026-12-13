package undecided.agiloom.outcomeAdaptation.internal;

import java.util.Collection;
import java.util.List;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ候補（INF-SR-07）のリポジトリ。 */
interface BacklogCandidateRepository extends CrudRepository<BacklogCandidate, SnowflakeId> {

  /** 指定したフィードバックから作成したバックログ候補を、作成日時の順で返す（UC-SR-014 基本フロー10）。 */
  List<BacklogCandidate> findByFeedbackIdInOrderByCreatedAtAscIdAsc(
      Collection<SnowflakeId> feedbackIds);
}
