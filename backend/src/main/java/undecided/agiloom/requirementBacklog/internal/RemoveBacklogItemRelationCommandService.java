package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;

/**
 * バックログアイテムの関連付けを削除するコマンドサービス（UC-BL-021）。
 *
 * <p>権限は、対象項目が属するスクラムチームのメンバー全員。
 */
@Service
@Transactional
class RemoveBacklogItemRelationCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final BacklogItemRelationRepository relationRepository;

  RemoveBacklogItemRelationCommandService(
      BacklogItemRepository backlogItemRepository,
      ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      BacklogItemRelationRepository relationRepository) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.relationRepository = relationRepository;
  }

  void execute(@NonNull RemoveBacklogItemRelationCommand command) {
    BacklogItemRelation relation =
        relationRepository
            .findById(command.getRelationId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Relation not found: " + command.getRelationId()));
    if (!relation.getSourceItemId().equals(command.getBacklogItemId())
        && !relation.getTargetItemId().equals(command.getBacklogItemId())) {
      throw new IllegalArgumentException("The relation does not belong to the backlog item");
    }
    BacklogItem backlogItem =
        backlogItemRepository
            .findById(command.getBacklogItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "BacklogItem not found: " + command.getBacklogItemId()));
    ScrumTeamSubset scrumTeam =
        scrumTeamSubsetRepository
            .findById(backlogItem.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "ScrumTeam not found: " + backlogItem.getScrumTeamId()));
    if (!scrumTeam.isTeamMember(command.getActorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members can manage backlog item relations");
    }
    relationRepository.delete(relation);
  }
}
