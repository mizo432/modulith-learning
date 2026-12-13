package undecided.agiloom.outcomeAdaptation.internal;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.supporting.snowflake.SnowflakeId;

/** 既存の Epic・Feature・Story の変更記録（UC-SR-011）のリポジトリ。 */
interface ExistingStoryChangeRepository extends JpaRepository<ExistingStoryChange, SnowflakeId> {

  /** 指定したフィードバックに基づく変更記録を、変更日時の順で返す（UC-SR-014 継続確認）。 */
  List<ExistingStoryChange> findByFeedbackIdInOrderByChangedAtAscIdAsc(
      Collection<SnowflakeId> feedbackIds);
}
