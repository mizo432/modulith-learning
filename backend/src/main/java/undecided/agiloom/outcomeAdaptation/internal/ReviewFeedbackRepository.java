package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.supporting.snowflake.SnowflakeId;

interface ReviewFeedbackRepository extends CrudRepository<ReviewFeedback, SnowflakeId> {

  /** Sprint Review の未分類のフィードバックを、記録日時・ID の昇順で返す（UC-SR-008 基本フロー2）。 */
  List<ReviewFeedback> findBySprintReviewIdAndCategoryIsNullOrderByRecordedAtAscIdAsc(
      SnowflakeId sprintReviewId);

  /** Sprint Review のフィードバックを、記録日時・ID の昇順で返す（UC-SR-009 基本フロー2 の未評価一覧の母集合）。 */
  List<ReviewFeedback> findBySprintReviewIdOrderByRecordedAtAscIdAsc(SnowflakeId sprintReviewId);
}
