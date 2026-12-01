package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** バックログアイテムの関連付けを削除するコマンドサービス（UC-BL-021）。 */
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
    throw new UnsupportedOperationException("not implemented yet");
  }
}
