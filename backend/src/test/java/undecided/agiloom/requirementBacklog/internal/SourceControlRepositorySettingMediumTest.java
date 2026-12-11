package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("ソース管理リポジトリ設定のDB連携（UC-BL-025、#1131）")
class SourceControlRepositorySettingMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(1131400L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1131401L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(1131410L);
  private static final String PLAIN_TOKEN = "secret-token-1131";

  @Autowired private SaveSourceControlRepositorySettingCommandService saveService;
  @Autowired private SourceControlRepositorySettingQueryService queryService;
  @Autowired private SourceControlRepositorySettingRepository settingRepository;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("ES-03テストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("候補取得先の項目")
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
  }

  private SaveSourceControlRepositorySettingCommand saveCommand(String accessToken) {
    return SaveSourceControlRepositorySettingCommand.builder()
        .scrumTeamId(TEAM_ID)
        .owner("mizo432")
        .repository("modulith-learning")
        .accessToken(accessToken)
        .actorEmployeeId(MEMBER_ID)
        .build();
  }

  @Test
  @DisplayName("設定を保存したとき、DB のトークン列は平文と異なる値で保存され、読み戻すと元のトークンに戻ること")
  void shouldEncryptTokenAtRest() {
    saveService.execute(saveCommand(PLAIN_TOKEN));
    entityManager.flush();
    entityManager.clear();

    String rawToken =
        jdbcTemplate.queryForObject(
            "SELECT access_token FROM undecided_ag.source_control_repository_settings"
                + " WHERE scrum_team_id = ?",
            String.class,
            TEAM_ID.value());
    assertThat(rawToken).isNotNull();
    assertThat(rawToken).isNotEqualTo(PLAIN_TOKEN);

    SourceControlRepositorySetting reloaded =
        settingRepository.findByScrumTeamId(TEAM_ID).orElseThrow();
    assertThat(reloaded.getAccessToken()).isEqualTo(PLAIN_TOKEN);
    assertThat(queryService.getSetting(TEAM_ID, MEMBER_ID).isTokenConfigured()).isTrue();
  }

  @Test
  @DisplayName("候補取得（スタブの GitHub クライアント）を行ったとき、候補が返ること")
  void shouldFetchCandidatesWithStubClient() {
    saveService.execute(saveCommand(PLAIN_TOKEN));
    GitHubSourceControlClient stubClient =
        new GitHubSourceControlClient(RestClient.create()) {
          @Override
          List<SourceControlCandidate> listCandidates(
              String owner,
              String repository,
              String accessToken,
              SourceControlLinkType linkType) {
            assertThat(owner).isEqualTo("mizo432");
            assertThat(repository).isEqualTo("modulith-learning");
            assertThat(accessToken).isEqualTo(PLAIN_TOKEN);
            return List.of(
                new SourceControlCandidate(
                    SourceControlLinkType.COMMIT,
                    "deadbeef",
                    "feat: スタブ",
                    "https://example.com/commit/deadbeef"));
          }
        };
    FetchSourceControlCandidatesQueryService fetchService =
        new FetchSourceControlCandidatesQueryService(
            backlogItemRepository, scrumTeamSubsetRepository, settingRepository, stubClient);

    SourceControlCandidatesResponse response =
        fetchService.fetch(ITEM_ID, SourceControlLinkType.COMMIT, MEMBER_ID);

    assertThat(response.getCandidates()).hasSize(1);
    assertThat(response.getCandidates().get(0).getIdentifier()).isEqualTo("deadbeef");
  }
}
