package undecided.agiloom.sprintExecution.internal.query;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.DailyScrumRepository;
import undecided.agiloom.sprintExecution.spi.DailyScrum;
import undecided.supporting.snowflake.SnowflakeId;

/** デイリースクラムの記録の参照サービス（UC-SP-016 の記録後の応答に使う）。 */
@Service
@Transactional(readOnly = true)
public class DailyScrumQueryService {

  private final DailyScrumRepository dailyScrumRepository;

  public DailyScrumQueryService(DailyScrumRepository dailyScrumRepository) {
    this.dailyScrumRepository = dailyScrumRepository;
  }

  public Optional<DailyScrum> findById(SnowflakeId id) {
    return dailyScrumRepository.findById(id);
  }
}
