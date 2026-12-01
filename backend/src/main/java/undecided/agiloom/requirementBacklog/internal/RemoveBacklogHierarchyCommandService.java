package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** バックログ階層解除サービス（UC-BL-011）。 */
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
    throw new UnsupportedOperationException("not implemented yet");
  }
}
