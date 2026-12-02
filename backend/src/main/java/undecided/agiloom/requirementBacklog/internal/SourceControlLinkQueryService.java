package undecided.agiloom.requirementBacklog.internal;

import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ項目のソース管理情報リンクを取得するクエリサービス（UC-BL-025）。 */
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
    throw new UnsupportedOperationException("not implemented yet");
  }
}
