package undecided.agiloom.sprintExecution.internal.query;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ビルド・デプロイ状況の参照サービス（UC-SP-019 ビルド・デプロイ状況を確認する）。
 *
 * <p>参照系のため、取得した状況は保存せず、イベントも発行しない（Issue #1076 計画）。
 */
@Service
@Transactional(readOnly = true)
public class BuildDeployStatusQueryService {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final CiCdPipelineClient ciCdPipelineClient;

  BuildDeployStatusQueryService(
      SprintRepository sprintRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      CiCdPipelineClient ciCdPipelineClient) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.ciCdPipelineClient = ciCdPipelineClient;
  }

  /**
   * スプリント内の Sprint Backlog 項目について、ES-04 からビルド・デプロイ状況を取得して返す。
   *
   * <p>スプリントと項目の存在を確かめてから ES-04 を呼ぶ。
   *
   * @throws EntityNotFoundException スプリントが存在しない（論理削除済みを含む）、または項目が存在しない
   *     （論理削除済み・別スプリントに属するものを含む）場合
   * @throws CiCdPipelineException ES-04 への接続や応答に失敗した場合（代替フロー 4a）
   */
  public BuildDeployStatus getBuildDeployStatus(
      SnowflakeId sprintId, SnowflakeId sprintBacklogItemId) {
    Sprints.requireNotDeleted(sprintRepository, sprintId);
    requireItemInSprint(sprintId, sprintBacklogItemId);
    return ciCdPipelineClient.fetch(sprintBacklogItemId);
  }

  private void requireItemInSprint(SnowflakeId sprintId, SnowflakeId itemId) {
    sprintBacklogItemRepository
        .findById(itemId)
        .filter(found -> found.getDeletedAt() == null)
        .filter(found -> sprintId.equals(found.getSprintId()))
        .orElseThrow(
            () -> new EntityNotFoundException("Sprint Backlog item not found: " + itemId.value()));
  }
}
