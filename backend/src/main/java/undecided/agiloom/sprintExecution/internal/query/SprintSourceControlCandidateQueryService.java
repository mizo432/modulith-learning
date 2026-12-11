package undecided.agiloom.sprintExecution.internal.query;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidateQuery;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Backlog項目に関連付けるソース管理情報の候補を ES-03 から取得するクエリサービス（UC-SP-018）。
 *
 * <p>ES-03 への接続に失敗した場合は {@link SourceControlExternalException} がそのまま伝わる。
 */
@Service
@Transactional(readOnly = true)
public class SprintSourceControlCandidateQueryService {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final SourceControlCandidateQuery sourceControlCandidateQuery;

  public SprintSourceControlCandidateQueryService(
      SprintRepository sprintRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      SourceControlCandidateQuery sourceControlCandidateQuery) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.sourceControlCandidateQuery = sourceControlCandidateQuery;
  }

  /**
   * 指定した種別の関連付け候補を取得する。
   *
   * @throws EntityNotFoundException 対象スプリント・Sprint Backlog項目が存在しない（論理削除済み・別スプリント所属を含む）場合
   * @throws IllegalStateException ES-03 と未連携の場合
   */
  public List<SourceControlCandidate> fetch(
      SnowflakeId sprintId, SnowflakeId sprintBacklogItemId, SourceControlLinkType linkType) {
    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    SprintBacklogItem item =
        sprintBacklogItemRepository
            .findById(sprintBacklogItemId)
            .filter(found -> found.getDeletedAt() == null)
            .filter(found -> sprintId.equals(found.getSprintId()))
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Sprint Backlog item not found: " + sprintBacklogItemId.value()));
    return sourceControlCandidateQuery.fetchCandidates(item.getBacklogItemId(), linkType);
  }
}
