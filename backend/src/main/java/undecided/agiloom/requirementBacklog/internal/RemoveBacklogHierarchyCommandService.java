package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogHierarchy;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ階層解除サービス（UC-BL-011）。
 *
 * <p>親子関係を1件解除します。解除された子はルート項目となり、
 * そのサブツリーの level は深さに合わせて再計算されます。
 * 解除はスクラムチームのメンバー（PO・SM を含む）のみ可能です。
 */
@Service
@Transactional
class RemoveBacklogHierarchyCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final BacklogHierarchyRepository hierarchyRepository;

  RemoveBacklogHierarchyCommandService(
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull BacklogHierarchyRepository hierarchyRepository) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.hierarchyRepository = hierarchyRepository;
  }

  void execute(@NonNull RemoveBacklogHierarchyCommand command) {
    BacklogHierarchy relation =
        hierarchyRepository
            .findByParentItemIdAndChildItemId(command.parentItemId(), command.childItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Backlog hierarchy not found: parent="
                            + command.parentItemId()
                            + ", child="
                            + command.childItemId()));

    BacklogItem parent =
        backlogItemRepository
            .findById(command.parentItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "BacklogItem not found: " + command.parentItemId()));
    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(parent.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Scrum team not found: " + parent.getScrumTeamId()));
    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException(
          "Only scrum team members can remove the backlog hierarchy");
    }

    hierarchyRepository.delete(relation);
    recalculateSubtreeLevels(command.childItemId(), 1);
  }

  /** 項目の子孫の level を、項目の level を起点に再計算する。 */
  private void recalculateSubtreeLevels(SnowflakeId itemId, int itemLevel) {
    for (BacklogHierarchy child : hierarchyRepository.findByParentItemId(itemId)) {
      child.updateLevel(itemLevel + 1);
      hierarchyRepository.save(child);
      recalculateSubtreeLevels(child.getChildItemId(), itemLevel + 1);
    }
  }
}
