package undecided.agiloom.sprintExecution.internal.query;

import jakarta.persistence.EntityNotFoundException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.DependencyRepository;
import undecided.agiloom.sprintExecution.internal.ImpedimentRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** スプリント進捗の参照サービス（UC-SP-014 スプリント進捗を確認する）。 */
@Service
@Transactional(readOnly = true)
public class SprintProgressQueryService {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final ImpedimentRepository impedimentRepository;
  private final DependencyRepository dependencyRepository;

  public SprintProgressQueryService(
      SprintRepository sprintRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      ImpedimentRepository impedimentRepository,
      DependencyRepository dependencyRepository) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.impedimentRepository = impedimentRepository;
    this.dependencyRepository = dependencyRepository;
  }

  /**
   * スプリントの作業状態・リスク・依存関係を返す。
   *
   * @throws EntityNotFoundException スプリントが存在しない（論理削除済みを含む）場合
   */
  public SprintProgress getProgress(@NonNull SnowflakeId sprintId) {
    Sprint sprint = requireSprint(sprintId);
    List<SprintBacklogItem> items =
        sprintBacklogItemRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(
            sprintId);
    Map<TaskStatus, Long> statusCounts = countByStatus(items);
    long total = items.size();
    long done = Objects.requireNonNull(statusCounts.get(TaskStatus.DONE));
    return new SprintProgress(
        sprint,
        items,
        statusCounts,
        total,
        done,
        progressRate(done, total),
        unresolvedImpediments(sprintId),
        dependenciesWithin(items));
  }

  private Sprint requireSprint(SnowflakeId sprintId) {
    return sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
  }

  private static Map<TaskStatus, Long> countByStatus(List<SprintBacklogItem> items) {
    Map<TaskStatus, Long> counts = new EnumMap<>(TaskStatus.class);
    for (TaskStatus status : TaskStatus.values()) {
      counts.put(status, 0L);
    }
    for (SprintBacklogItem item : items) {
      counts.merge(item.getStatus(), 1L, Long::sum);
    }
    return Collections.unmodifiableMap(counts);
  }

  // 100% は全件完了のときだけにするため、四捨五入ではなく切り捨てる
  private static int progressRate(long done, long total) {
    return total == 0 ? 0 : (int) (done * 100 / total);
  }

  private List<Impediment> unresolvedImpediments(SnowflakeId sprintId) {
    return impedimentRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(sprintId)
        .stream()
        .filter(impediment -> impediment.getStatus() != ImpedimentStatus.RESOLVED)
        .toList();
  }

  private List<Dependency> dependenciesWithin(List<SprintBacklogItem> items) {
    if (items.isEmpty()) {
      return List.of();
    }
    Set<SnowflakeId> itemIds =
        items.stream().map(SprintBacklogItem::getId).collect(Collectors.toUnmodifiableSet());
    return dependencyRepository
        .findBySourceItemIdInAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(itemIds)
        .stream()
        .filter(dependency -> itemIds.contains(dependency.getTargetItemId()))
        .toList();
  }
}
