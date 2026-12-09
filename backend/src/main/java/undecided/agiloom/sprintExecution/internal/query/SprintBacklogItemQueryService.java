package undecided.agiloom.sprintExecution.internal.query;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Backlog項目の参照サービス。 */
@Service
@Transactional(readOnly = true)
public class SprintBacklogItemQueryService {

  private final SprintBacklogItemRepository sprintBacklogItemRepository;

  public SprintBacklogItemQueryService(SprintBacklogItemRepository sprintBacklogItemRepository) {
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
  }

  public Optional<SprintBacklogItem> findById(SnowflakeId id) {
    return sprintBacklogItemRepository.findById(id);
  }
}
