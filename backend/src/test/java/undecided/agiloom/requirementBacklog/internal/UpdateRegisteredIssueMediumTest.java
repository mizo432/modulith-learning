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
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueStatus;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueUrgency;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("課題更新のDB連携（UC-BL-002）")
class UpdateRegisteredIssueMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(814010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(814011L);

  @Autowired private CreateRegisteredIssueCommandService createService;
  @Autowired private UpdateRegisteredIssueCommandService updateService;
  @Autowired private RegisteredIssueQueryService queryService;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("課題更新テストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
  }

  @Test
  @DisplayName("更新した課題がDBに反映され、詳細取得で新しい値が読めること")
  void shouldPersistUpdate() {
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

    updateService.execute(
        UpdateRegisteredIssueCommand.builder()
            .issueId(id)
            .title("集計作業の自動化（改訂）")
            .details("手作業の集計を自動化したい（改訂）")
            .impact("リリースが1週間遅れる")
            .background("現行の手作業に時間がかかっている")
            .status(RegisteredIssueStatus.OPEN)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    RegisteredIssue updated = queryService.findById(id).orElseThrow();
    assertThat(updated.getTitle()).isEqualTo("集計作業の自動化（改訂）");
    assertThat(updated.getDetails()).isEqualTo("手作業の集計を自動化したい（改訂）");
    assertThat(updated.getImpact()).isEqualTo("リリースが1週間遅れる");
    assertThat(updated.getBackground()).isEqualTo("現行の手作業に時間がかかっている");
    assertThat(updated.getRegistrantEmployeeId()).isEqualTo(MEMBER_ID);
  }

  @Test
  @DisplayName("状態と緊急度を更新した課題がDBに反映されること")
  void shouldPersistStatusAndUrgency() {
    SnowflakeId id =
        createService.execute(
            CreateRegisteredIssueCommand.builder()
                .scrumTeamId(TEAM_ID)
                .title("検索が遅い")
                .details("一覧表示に10秒かかる")
                .urgency(RegisteredIssueUrgency.HIGH)
                .actorEmployeeId(MEMBER_ID)
                .build());

    RegisteredIssue created = queryService.findById(id).orElseThrow();
    assertThat(created.getStatus()).isEqualTo(RegisteredIssueStatus.OPEN);
    assertThat(created.getUrgency()).isEqualTo(RegisteredIssueUrgency.HIGH);

    updateService.execute(
        UpdateRegisteredIssueCommand.builder()
            .issueId(id)
            .title("検索が遅い")
            .details("一覧表示に10秒かかる")
            .status(RegisteredIssueStatus.IN_PROGRESS)
            .urgency(RegisteredIssueUrgency.LOW)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    RegisteredIssue updated = queryService.findById(id).orElseThrow();
    assertThat(updated.getStatus()).isEqualTo(RegisteredIssueStatus.IN_PROGRESS);
    assertThat(updated.getUrgency()).isEqualTo(RegisteredIssueUrgency.LOW);
  }
}
