package undecided.agiloom.sprintExecution.internal;

import java.time.LocalDate;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.sprintExecution.spi.DailyScrum;
import undecided.supporting.snowflake.SnowflakeId;

/** デイリースクラムの記録のリポジトリ（UC-SP-016）。 */
public interface DailyScrumRepository extends CrudRepository<DailyScrum, SnowflakeId> {

  /** スプリントに、指定日の未削除の記録があるかを返す（同じ日付の記録は 1 回のみ）。 */
  boolean existsBySprintIdAndScrumDateAndDeletedAtIsNull(SnowflakeId sprintId, LocalDate scrumDate);
}
