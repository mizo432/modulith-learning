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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("課題のDB連携（UC-BL-001）")
class RegisteredIssueMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(813010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(813011L);

  @Autowired private CreateRegisteredIssueCommandService createService;
  @Autowired private RegisteredIssueQueryService queryService;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("課題テストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
  }

  @Test
  @DisplayName("登録した課題がDBに保存され、一覧と詳細で取得できること")
  void shouldPersistAndRead() {
    SnowflakeId id =
        createService.execute(
            CreateRegisteredIssueCommand.builder()
                .scrumTeamId(TEAM_ID)
                .title("集計作業の自動化")
                .details("手作業の集計を自動化したい")
                .impact("リリースが遅れる")
                .background("現行の手作業に時間がかかっている")
                .actorEmployeeId(MEMBER_ID)
                .build());
    entityManager.flush();
    entityManager.clear();

    List<RegisteredIssue> issues = queryService.findByScrumTeamId(TEAM_ID);
    assertThat(issues).hasSize(1);
    RegisteredIssue saved = issues.get(0);
    assertThat(saved.getId()).isEqualTo(id);
    assertThat(saved.getTitle()).isEqualTo("集計作業の自動化");
    assertThat(saved.getDetails()).isEqualTo("手作業の集計を自動化したい");
    assertThat(saved.getImpact()).isEqualTo("リリースが遅れる");
    assertThat(saved.getBackground()).isEqualTo("現行の手作業に時間がかかっている");
    assertThat(saved.getRegistrantEmployeeId()).isEqualTo(MEMBER_ID);

    assertThat(queryService.findById(id)).isPresent();
  }
}
