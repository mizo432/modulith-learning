package undecided.agiloom.sprintExecution.internal.query;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.ImpedimentRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.supporting.snowflake.SnowflakeId;

/** 障害の参照サービス（UC-SP-011 障害を参照する）。 */
@Service
@Transactional(readOnly = true)
public class ImpedimentQueryService {

  private final SprintRepository sprintRepository;
  private final ImpedimentRepository impedimentRepository;

  public ImpedimentQueryService(
      SprintRepository sprintRepository, ImpedimentRepository impedimentRepository) {
    this.sprintRepository = sprintRepository;
    this.impedimentRepository = impedimentRepository;
  }

  public Optional<Impediment> findById(SnowflakeId id) {
    return impedimentRepository.findById(id);
  }

  /**
   * スプリントの障害一覧を登録日時・IDの昇順で返す（論理削除済みは除く）。
   *
   * @throws EntityNotFoundException スプリントが存在しない（論理削除済みを含む）場合
   */
  public List<Impediment> findAllBySprintId(@NonNull SnowflakeId sprintId) {
    requireSprint(sprintId);
    return impedimentRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(sprintId);
  }

  /**
   * スプリント内の障害を返す。
   *
   * @throws EntityNotFoundException スプリントまたは障害が存在しない（論理削除済み・別スプリントを含む）場合
   */
  public Impediment getBySprintIdAndId(
      @NonNull SnowflakeId sprintId, @NonNull SnowflakeId impedimentId) {
    requireSprint(sprintId);
    return impedimentRepository
        .findById(impedimentId)
        .filter(found -> found.getDeletedAt() == null)
        .filter(found -> found.getSprintId().equals(sprintId))
        .orElseThrow(
            () -> new EntityNotFoundException("Impediment not found: " + impedimentId.value()));
  }

  private void requireSprint(SnowflakeId sprintId) {
    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
  }
}
