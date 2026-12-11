package undecided.agiloom.requirementBacklog.internal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ES-03 から関連付け候補を取得するクエリサービス（UC-BL-025、Issue #1131）。
 *
 * <p>バックログ項目の所属チームのリポジトリ設定を使い、GitHub API から候補を取得します。
 * ES-03 への接続に失敗した場合は {@link SourceControlExternalException} が伝播し、API では 502 として返します。
 */
@Service
@Transactional(readOnly = true)
class FetchSourceControlCandidatesQueryService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final SourceControlRepositorySettingRepository settingRepository;
  private final GitHubSourceControlClient gitHubClient;

  FetchSourceControlCandidatesQueryService(
      BacklogItemRepository backlogItemRepository,
      ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      SourceControlRepositorySettingRepository settingRepository,
      GitHubSourceControlClient gitHubClient) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.settingRepository = settingRepository;
    this.gitHubClient = gitHubClient;
  }

  SourceControlCandidatesResponse fetch(
      SnowflakeId backlogItemId, SourceControlLinkType linkType, SnowflakeId actorEmployeeId) {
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
          "Only team members can fetch source control candidates");
    }
    SourceControlRepositorySetting setting =
        settingRepository
            .findByScrumTeamId(backlogItem.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Source control repository setting not found for scrum team: "
                            + backlogItem.getScrumTeamId()));
    return SourceControlCandidatesResponse.builder()
        .candidates(
            gitHubClient
                .listCandidates(
                    setting.getOwner(), setting.getRepository(), setting.getAccessToken(), linkType)
                .stream()
                .map(SourceControlCandidateResponse::from)
                .toList())
        .build();
  }
}
