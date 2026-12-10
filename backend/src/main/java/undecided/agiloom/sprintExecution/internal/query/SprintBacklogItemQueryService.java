package undecided.agiloom.sprintExecution.internal.query;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Backlog項目の参照サービス。 */
@Service
@Transactional(readOnly = true)
public class SprintBacklogItemQueryService {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;

  public SprintBacklogItemQueryService(
      SprintRepository sprintRepository, SprintBacklogItemRepository sprintBacklogItemRepository) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
  }

  public Optional<SprintBacklogItem> findById(SnowflakeId id) {
    return sprintBacklogItemRepository.findById(id);
  }

  /**
   * スプリントの Sprint Backlog 項目一覧を返す（論理削除済みは除く、UC-SR-001 基本フロー3・4）。
   *
   * @throws EntityNotFoundException スプリントが存在しない（論理削除済みを含む）場合
   */
  public List<SprintBacklogItem> findAllBySprintId(SnowflakeId sprintId) {
    requireSprint(sprintId);
    return sprintBacklogItemRepository.findBySprintId(sprintId).stream()
        .filter(item -> item.getDeletedAt() == null)
        .toList();
  }

  private void requireSprint(SnowflakeId sprintId) {
    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
  }
}
