package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ項目のソース管理情報リンクを取得するクエリサービス（UC-BL-025）。
 *
 * <p>参照権限は SCR-011 の定義どおりチームメンバー全員とし、作成順に返します。
 */
@Service
@Transactional(readOnly = true)
class SourceControlLinkQueryService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final BacklogItemSourceControlLinkRepository linkRepository;

  SourceControlLinkQueryService(
      BacklogItemRepository backlogItemRepository,
      ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      BacklogItemSourceControlLinkRepository linkRepository) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.linkRepository = linkRepository;
  }

  BacklogItemSourceControlLinksResponse getLinks(
      @NonNull SnowflakeId backlogItemId, @NonNull SnowflakeId actorEmployeeId) {
    BacklogItem backlogItem =
        backlogItemRepository
            .findById(backlogItemId)
            .orElseThrow(
                () -> new IllegalArgumentException("BacklogItem not found: " + backlogItemId));
    ScrumTeamSubset scrumTeam =
        scrumTeamSubsetRepository
            .findById(backlogItem.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "ScrumTeam not found: " + backlogItem.getScrumTeamId()));
    if (!scrumTeam.isTeamMember(actorEmployeeId)) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members can view source control links");
    }
    List<SourceControlLinkResponse> links =
        linkRepository.findByBacklogItemIdOrderByCreatedAtAsc(backlogItemId).stream()
            .map(SourceControlLinkQueryService::toResponse)
            .toList();
    return BacklogItemSourceControlLinksResponse.builder()
        .backlogItemId(backlogItemId)
        .links(links)
        .build();
  }

  private static SourceControlLinkResponse toResponse(BacklogItemSourceControlLink link) {
    return SourceControlLinkResponse.builder()
        .linkId(link.getId())
        .linkType(link.getLinkType())
        .linkTypeLabel(link.getLinkType().label())
        .identifier(link.getIdentifier())
        .url(link.getUrl())
        .title(link.getTitle())
        .linkedBy(link.getLinkedBy())
        .createdAt(link.getCreatedAt())
        .build();
  }
}
