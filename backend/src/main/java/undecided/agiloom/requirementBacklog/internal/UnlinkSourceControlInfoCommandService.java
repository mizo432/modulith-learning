package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;

/**
 * バックログ項目のソース管理情報の関連付けを解除するコマンドサービス（UC-BL-025）。
 *
 * <p>権限は、対象項目が属するスクラムチームのメンバー全員。
 */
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
    BacklogItemSourceControlLink link =
        linkRepository
            .findById(command.getLinkId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Source control link not found: " + command.getLinkId()));
    if (!link.getBacklogItemId().equals(command.getBacklogItemId())) {
      throw new IllegalArgumentException(
          "The source control link does not belong to the backlog item");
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
          "Only team members can manage source control links");
    }
    linkRepository.delete(link);
  }
}
