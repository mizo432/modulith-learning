package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Board のコマンドが操作対象のスプリントと Sprint Backlog項目を取得する規則。
 *
 * <p>論理削除済みのスプリント・項目と、別スプリントに属する項目は存在しないものとして扱う（404）。
 */
final class SprintBacklogItemLookup {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;

  SprintBacklogItemLookup(
      SprintRepository sprintRepository, SprintBacklogItemRepository sprintBacklogItemRepository) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
  }

  /**
   * 論理削除されていないスプリントを返す。
   *
   * @throws EntityNotFoundException スプリントが存在しない、または論理削除済みの場合
   */
  Sprint requireActiveSprint(SnowflakeId sprintId) {
    return sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
  }

  /**
   * 指定スプリントに属する、論理削除されていない Sprint Backlog項目を返す。
   *
   * @throws EntityNotFoundException 項目が存在しない、論理削除済み、または別スプリントに属する場合
   */
  SprintBacklogItem requireItemInSprint(SnowflakeId sprintId, SnowflakeId itemId) {
    return sprintBacklogItemRepository
        .findById(itemId)
        .filter(found -> found.getDeletedAt() == null)
        .filter(found -> sprintId.equals(found.getSprintId()))
        .orElseThrow(
            () -> new EntityNotFoundException("Sprint Backlog item not found: " + itemId.value()));
  }
}
