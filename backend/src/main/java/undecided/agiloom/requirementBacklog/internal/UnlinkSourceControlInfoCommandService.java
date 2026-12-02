package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** バックログ項目のソース管理情報の関連付けを解除するコマンドサービス（UC-BL-025）。 */
@Service
@Transactional
class UnlinkSourceControlInfoCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final BacklogItemSourceControlLinkRepository linkRepository;

  UnlinkSourceControlInfoCommandService(
      BacklogItemRepository backlogItemRepository,
      ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      BacklogItemSourceControlLinkRepository linkRepository) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.linkRepository = linkRepository;
  }

  void execute(@NonNull UnlinkSourceControlInfoCommand command) {
    throw new UnsupportedOperationException("not implemented yet");
  }
}
