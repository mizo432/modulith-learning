package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ES-03からの関連付け候補の取得（UC-BL-025、#1131）")
class FetchSourceControlCandidatesQueryServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(1131300L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1131301L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1131302L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(1131310L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 15, 0);

  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private SourceControlRepositorySettingRepository settingRepository;
  @Mock private GitHubSourceControlClient gitHubClient;

  private FetchSourceControlCandidatesQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new FetchSourceControlCandidatesQueryService(
            backlogItemRepository, scrumTeamSubsetRepository, settingRepository, gitHubClient);
    lenient().when(backlogItemRepository.findById(ITEM_ID))
        .thenReturn(
            Optional.of(
                BacklogItem.builder()
                    .id(ITEM_ID)
                    .title("項目")
                    .creatorName("作成者")
                    .scrumTeamId(TEAM_ID)
                    .createdAt(NOW)
                    .updatedAt(NOW)
                    .build()));
    lenient().when(scrumTeamSubsetRepository.findById(TEAM_ID))
        .thenReturn(
            Optional.of(
                ScrumTeamSubset.builder()
                    .id(TEAM_ID)
                    .name("テストチーム")
                    .memberEmployeeIds(List.of(MEMBER_ID))
                    .updatedAt(NOW)
                    .build()));
    lenient().when(settingRepository.findByScrumTeamId(TEAM_ID))
        .thenReturn(
            Optional.of(
                SourceControlRepositorySetting.builder()
                    .id(SnowflakeId.of(1131303L))
                    .scrumTeamId(TEAM_ID)
                    .owner("mizo432")
                    .repository("modulith-learning")
                    .accessToken("token-1")
                    .createdAt(NOW)
                    .updatedAt(NOW)
                    .build()));
  }

  @Test
  @DisplayName("候補取得でコミットを選んだとき、GitHub のコミット一覧が候補として返る")
  void shouldFetchCommits() {
    when(gitHubClient.listCandidates(
            "mizo432", "modulith-learning", "token-1", SourceControlLinkType.COMMIT))
        .thenReturn(
            List.of(
                new SourceControlCandidate(
                    SourceControlLinkType.COMMIT,
                    "abc123",
                    "feat: 追加",
                    "https://github.com/mizo432/modulith-learning/commit/abc123")));

    SourceControlCandidatesResponse response =
        service.fetch(ITEM_ID, SourceControlLinkType.COMMIT, MEMBER_ID);

    assertThat(response.getCandidates()).hasSize(1);
    SourceControlCandidateResponse candidate = response.getCandidates().get(0);
    assertThat(candidate.getLinkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(candidate.getLinkTypeLabel()).isEqualTo("コミット");
    assertThat(candidate.getIdentifier()).isEqualTo("abc123");
    assertThat(candidate.getTitle()).isEqualTo("feat: 追加");
  }

  @Test
  @DisplayName("候補取得でブランチを選んだとき、GitHub のブランチ一覧が候補として返る")
  void shouldFetchBranches() {
    when(gitHubClient.listCandidates(
            "mizo432", "modulith-learning", "token-1", SourceControlLinkType.BRANCH))
        .thenReturn(
            List.of(new SourceControlCandidate(SourceControlLinkType.BRANCH, "main", "main", null)));

    SourceControlCandidatesResponse response =
        service.fetch(ITEM_ID, SourceControlLinkType.BRANCH, MEMBER_ID);

    assertThat(response.getCandidates()).hasSize(1);
    assertThat(response.getCandidates().get(0).getIdentifier()).isEqualTo("main");
  }

  @Test
  @DisplayName("候補取得でプルリクエストを選んだとき、GitHub のPR一覧が候補として返る")
  void shouldFetchPullRequests() {
    when(gitHubClient.listCandidates(
            "mizo432", "modulith-learning", "token-1", SourceControlLinkType.PULL_REQUEST))
        .thenReturn(
            List.of(
                new SourceControlCandidate(
                    SourceControlLinkType.PULL_REQUEST,
                    "42",
                    "feat: 追加",
                    "https://github.com/mizo432/modulith-learning/pull/42")));

    SourceControlCandidatesResponse response =
        service.fetch(ITEM_ID, SourceControlLinkType.PULL_REQUEST, MEMBER_ID);

    assertThat(response.getCandidates()).hasSize(1);
    assertThat(response.getCandidates().get(0).getIdentifier()).isEqualTo("42");
  }

  @Test
  @DisplayName("リポジトリ設定が無いとき、候補取得は例外となる")
  void shouldFailWhenSettingMissing() {
    when(settingRepository.findByScrumTeamId(TEAM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.fetch(ITEM_ID, SourceControlLinkType.COMMIT, MEMBER_ID))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("チームメンバーでないとき、候補取得は権限例外となる")
  void shouldFailWhenNotTeamMember() {
    assertThatThrownBy(() -> service.fetch(ITEM_ID, SourceControlLinkType.COMMIT, OUTSIDER_ID))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }

  @Test
  @DisplayName("GitHub API がエラーを返したとき、候補取得は外部システム例外となる")
  void shouldPropagateExternalException() {
    when(gitHubClient.listCandidates(
            "mizo432", "modulith-learning", "token-1", SourceControlLinkType.COMMIT))
        .thenThrow(new SourceControlExternalException("GitHub API error: 401"));

    assertThatThrownBy(() -> service.fetch(ITEM_ID, SourceControlLinkType.COMMIT, MEMBER_ID))
        .isInstanceOf(SourceControlExternalException.class);
  }

  @Test
  @DisplayName("バックログ項目が存在しないとき、候補取得は例外となる")
  void shouldFailWhenItemNotFound() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.fetch(ITEM_ID, SourceControlLinkType.COMMIT, MEMBER_ID))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
