package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("他モジュール向けES-03候補取得クエリの実装（UC-SP-018）")
class SourceControlCandidateQueryImplTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(1075300L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(1075310L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);

  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private SourceControlRepositorySettingRepository settingRepository;
  @Mock private GitHubSourceControlClient gitHubClient;

  private SourceControlCandidateQueryImpl query;

  @BeforeEach
  void setUp() {
    query = new SourceControlCandidateQueryImpl(backlogItemRepository, settingRepository, gitHubClient);
    when(backlogItemRepository.findById(ITEM_ID))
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
    when(settingRepository.findByScrumTeamId(TEAM_ID))
        .thenReturn(
            Optional.of(
                SourceControlRepositorySetting.builder()
                    .id(SnowflakeId.of(1075303L))
                    .scrumTeamId(TEAM_ID)
                    .owner("mizo432")
                    .repository("modulith-learning")
                    .accessToken("token-1075")
                    .createdAt(NOW)
                    .updatedAt(NOW)
                    .build()));
  }

  @Test
  @DisplayName("候補を取得したとき、項目の所属チームのリポジトリ設定（オーナー・リポジトリ・トークン）と種別でGitHubから取得した一覧を返す")
  void shouldFetchCandidatesUsingTeamSetting() {
    List<SourceControlCandidate> candidates =
        List.of(new SourceControlCandidate(SourceControlLinkType.BRANCH, "main", "main", null));
    when(gitHubClient.listCandidates(
            "mizo432", "modulith-learning", "token-1075", SourceControlLinkType.BRANCH))
        .thenReturn(candidates);

    List<SourceControlCandidate> result =
        query.fetchCandidates(ITEM_ID, SourceControlLinkType.BRANCH);

    assertThat(result).containsExactlyElementsOf(candidates);
  }

  @Test
  @DisplayName("バックログ項目が存在しないとき、IllegalStateExceptionとなりGitHubへ問い合わせない")
  void shouldRejectWhenBacklogItemMissing() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> query.fetchCandidates(ITEM_ID, SourceControlLinkType.COMMIT))
        .isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(gitHubClient);
  }

  @Test
  @DisplayName("所属チームにリポジトリ設定が無い（ES-03と未連携）とき、IllegalStateExceptionとなりGitHubへ問い合わせない")
  void shouldRejectWhenNotConnected() {
    when(settingRepository.findByScrumTeamId(TEAM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> query.fetchCandidates(ITEM_ID, SourceControlLinkType.COMMIT))
        .isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(gitHubClient);
  }

  @Test
  @DisplayName("GitHubへの接続に失敗したとき、SourceControlExternalExceptionがそのまま伝わる")
  void shouldPropagateGitHubFailure() {
    SourceControlExternalException failure =
        new SourceControlExternalException("GitHub API error: 403 FORBIDDEN");
    when(gitHubClient.listCandidates(
            "mizo432", "modulith-learning", "token-1075", SourceControlLinkType.COMMIT))
        .thenThrow(failure);

    assertThatThrownBy(() -> query.fetchCandidates(ITEM_ID, SourceControlLinkType.COMMIT))
        .isSameAs(failure);
  }
}
