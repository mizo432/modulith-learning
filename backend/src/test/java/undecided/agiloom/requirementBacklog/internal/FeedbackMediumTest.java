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
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.agiloom.requirementBacklog.spi.FeedbackCategory;
import undecided.agiloom.requirementBacklog.spi.FeedbackStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("フィードバックのDB連携（UC-BL-004）")
class FeedbackMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(816010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(816011L);
  private static final SnowflakeId PROBLEM_ID = SnowflakeId.of(816099L);

  @Autowired private CreateFeedbackCommandService createService;
  @Autowired private UpdateFeedbackCommandService updateService;
  @Autowired private FeedbackQueryService queryService;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("フィードバックテストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
  }

  @Test
  @DisplayName("登録したフィードバックがDBに保存され、一覧と詳細で取得できること")
  void shouldPersistAndRead() {
    SnowflakeId id =
        createService.execute(
            CreateFeedbackCommand.builder()
                .scrumTeamId(TEAM_ID)
                .content("画面の反応が遅い")
                .rating(4)
                .problemId(PROBLEM_ID)
                .actorEmployeeId(MEMBER_ID)
                .build());
    entityManager.flush();
    entityManager.clear();

    List<Feedback> feedbacks = queryService.findByScrumTeamId(TEAM_ID);
    assertThat(feedbacks).hasSize(1);
    Feedback saved = feedbacks.get(0);
    assertThat(saved.getId()).isEqualTo(id);
    assertThat(saved.getContent()).isEqualTo("画面の反応が遅い");
    assertThat(saved.getRating()).isEqualTo(4);
    assertThat(saved.getProblemId()).isEqualTo(PROBLEM_ID);
    assertThat(saved.getStatus()).isEqualTo(FeedbackStatus.NEW);
    assertThat(saved.getSubmitterEmployeeId()).isEqualTo(MEMBER_ID);

    assertThat(queryService.findById(id)).isPresent();
  }

  @Test
  @DisplayName("更新したフィードバックの状態と判断理由がDBに反映されること")
  void shouldUpdateAndPersist() {
    SnowflakeId id =
        createService.execute(
            CreateFeedbackCommand.builder()
                .scrumTeamId(TEAM_ID)
                .content("検索結果が見づらい")
                .actorEmployeeId(MEMBER_ID)
                .build());
    updateService.execute(
        UpdateFeedbackCommand.builder()
            .feedbackId(id)
            .status(FeedbackStatus.HANDLED)
            .handlingReason("対応完了")
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    Feedback updated = queryService.findById(id).orElseThrow();
    assertThat(updated.getStatus()).isEqualTo(FeedbackStatus.HANDLED);
    assertThat(updated.getHandlingReason()).isEqualTo("対応完了");
  }

  @Test
  @DisplayName("カテゴリを指定して登録したフィードバックを再取得したとき、カテゴリが永続化されていること")
  void shouldPersistCategory() {
    SnowflakeId id =
        createService.execute(
            CreateFeedbackCommand.builder()
                .scrumTeamId(TEAM_ID)
                .content("印刷レイアウトを改善してほしい")
                .category(FeedbackCategory.IMPROVEMENT)
                .actorEmployeeId(MEMBER_ID)
                .build());
    entityManager.flush();
    entityManager.clear();

    Feedback saved = queryService.findById(id).orElseThrow();
    assertThat(saved.getCategory()).isEqualTo(FeedbackCategory.IMPROVEMENT);
  }
}
