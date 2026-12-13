package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.supporting.snowflake.SnowflakeId;

/** Review決定事項（INF-SR-08）のリポジトリ。継続確認事項（INF-SR-09）は決定事項と一緒に保存する。 */
interface ReviewDecisionRepository extends CrudRepository<ReviewDecision, SnowflakeId> {

  /** Sprint Review の決定事項を、記録日時の順で返す（UC-SR-014 基本フロー11）。 */
  List<ReviewDecision> findBySprintReviewIdOrderByRecordedAtAscIdAsc(SnowflakeId sprintReviewId);
}
