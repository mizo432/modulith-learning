package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidateQuery;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;

/** SourceControlCandidateQuery の実装（UC-SP-018）。 */
@Service
@Transactional(readOnly = true)
class SourceControlCandidateQueryImpl implements SourceControlCandidateQuery {

  private final BacklogItemRepository backlogItemRepository;
  private final SourceControlRepositorySettingRepository settingRepository;
  private final GitHubSourceControlClient gitHubClient;

  SourceControlCandidateQueryImpl(
      BacklogItemRepository backlogItemRepository,
      SourceControlRepositorySettingRepository settingRepository,
      GitHubSourceControlClient gitHubClient) {
    this.backlogItemRepository = backlogItemRepository;
    this.settingRepository = settingRepository;
    this.gitHubClient = gitHubClient;
  }

  @Override
  public List<SourceControlCandidate> fetchCandidates(
      SnowflakeId backlogItemId, SourceControlLinkType linkType) {
    BacklogItem backlogItem =
        backlogItemRepository
            .findById(backlogItemId)
            .orElseThrow(
                () -> new IllegalStateException("BacklogItem not found: " + backlogItemId.value()));
    SourceControlRepositorySetting setting =
        settingRepository
            .findByScrumTeamId(backlogItem.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Source control repository setting not found for scrum team: "
                            + backlogItem.getScrumTeamId().value()));
    return gitHubClient.listCandidates(
        setting.getOwner(), setting.getRepository(), setting.getAccessToken(), linkType);
  }
}
