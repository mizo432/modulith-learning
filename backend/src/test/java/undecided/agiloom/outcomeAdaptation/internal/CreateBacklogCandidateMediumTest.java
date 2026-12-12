package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateCreated;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバックからバックログ候補を作成する（UC-SR-010）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、UC-SR-009 の決定 API で対応方針を決めたフィードバックについて、作成 API から PO の
 * 判定ポート（productDiscovery 側）、sprint_review_backlog_candidates への保存、EVT-SR-010 の受信までを通して確かめる。
 * requirementBacklog の backlog_items には書き込まないこと（spec 実装方針、計画R1・R2）も DB の件数で確かめる。
 *
 * <p>フィードバックは、記録の API が開催中の状態を必要とするため、リポジトリで保存する（DecideReviewFeedbackDispositionMediumTest
 * と同じ方針）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  CreateBacklogCandidateMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("フィードバックからバックログ候補を作成する統合テスト（UC-SR-010）")
class CreateBacklogCandidateMediumTest {

  static final List<BacklogCandidateCreated> CREATED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    BacklogCandidateCreatedRecorder backlogCandidateCreatedRecorder() {
      return new BacklogCandidateCreatedRecorder();
    }
  }

  static class BacklogCandidateCreatedRecorder {
    @EventListener
    void on(BacklogCandidateCreated event) {
      CREATED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(982_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(982_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(982_003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(982_009L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final String REASON = "Product Goal の検索体験の改善に直結するため";
  private static final String TITLE = "検索結果を関連度順に並べ替える";
  private static final String DESCRIPTION = "ステークホルダーの要望から作成した候補";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private ReviewFeedbackRepository reviewFeedbackRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 992_000L;

  private SnowflakeId sprintId;

  @BeforeEach
  void setUp() {
    CREATED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SRバックログ候補統合テスト用プロダクト")
                .description("UC-SR-010")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SRバックログ候補統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("山田 PO")
            .smEmployeeId(SM_ID)
            .smName("佐藤 SM")
            .memberEmployeeIds(List.of(PO_ID, SM_ID, DEVELOPER_ID))
            .product(product)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return teamId;
  }

  private SnowflakeId createCompletedSprint() {
    SnowflakeId id = SnowflakeId.of(nextId++);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(nextId++))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.COMPLETED)
            .teamId(createTeam())
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build());
    return id;
  }

  private SnowflakeId startReview(SnowflakeId targetSprintId) {
    return startSprintReviewCommandService.execute(
        new StartSprintReviewCommand(targetSprintId, PO_ID));
  }

  /** Sprint Review にフィードバックを記録する（記録の API は開催中の状態が必要なため、リポジトリで保存する）。 */
  private SnowflakeId recordFeedback(SnowflakeId sprintReviewId) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    reviewFeedbackRepository.save(
        ReviewFeedback.record(
            id,
            sprintReviewId,
            "検索結果の並び順を関連度順にしてほしい",
            "顧客 花子",
            null,
            List.of(),
            List.of(),
            STAKEHOLDER_ID,
            RECORDED_AT));
    entityManager.flush();
    return id;
  }

  /** UC-SR-009 の決定 API で、フィードバックの対応方針を決定する（確認項目を持たない NEED_INFO 以外の方針に限る）。 */
  private void decide(SnowflakeId targetSprintId, SnowflakeId feedbackId, String disposition)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/sprints/"
                            + targetSprintId.value()
                            + "/sprint-review/feedbacks/"
                            + feedbackId.value()
                            + "/disposition")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"actorEmployeeId\":\""
                            + PO_ID.value()
                            + "\",\"disposition\":\""
                            + disposition
                            + "\",\"reason\":\""
                            + REASON
                            + "\"}"))
            .andReturn();
    assertThat(result.getResponse().getStatus()).as("対応方針の決定").isEqualTo(200);
    entityManager.flush();
  }

  private static String body(SnowflakeId actorId, String type, String title, int priority) {
    return "{\"actorEmployeeId\":\""
        + actorId.value()
        + "\",\"type\":\""
        + type
        + "\",\"title\":\""
        + title
        + "\",\"description\":\""
        + DESCRIPTION
        + "\",\"priority\":"
        + priority
        + "}";
  }

  private MvcResult postCandidate(SnowflakeId feedbackId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/sprints/"
                            + sprintId.value()
                            + "/sprint-review/feedbacks/"
                            + feedbackId.value()
                            + "/backlog-candidates")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  /** フィードバックから作成された候補の行（feedback_id は {@code @Id} でないため数値で照会できる）。 */
  private List<Map<String, Object>> candidateRows(SnowflakeId feedbackId) {
    return jdbcTemplate.queryForList(
        "SELECT id, type, title, description, priority, created_at, version"
            + " FROM undecided_ag.sprint_review_backlog_candidates WHERE feedback_id = ?"
            + " ORDER BY created_at, id",
        feedbackId.value());
  }

  private long backlogItemCount() {
    Long count =
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM undecided_ag.backlog_items", Long.class);
    return count == null ? 0L : count;
  }

  /** 対応方針を ADD_BACKLOG に決定したフィードバックを用意する。 */
  private SnowflakeId givenAddBacklogFeedback() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId);
    decide(sprintId, feedbackId, "ADD_BACKLOG");
    return feedbackId;
  }

  // ---- 作成（POST） ----

  @Test
  @DisplayName("ADD_BACKLOGのフィードバックからPOが作成したとき、200で候補を返し、DBに元のフィードバックID・コード値の種類・タイトル・説明・優先順位・作成日時・version 0で1行保存される（基本フロー3〜9）")
  void shouldPersistCandidate() throws Exception {
    SnowflakeId feedbackId = givenAddBacklogFeedback();

    MvcResult result = postCandidate(feedbackId, body(PO_ID, "STORY", TITLE, 2));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.feedbackId"))
        .isEqualTo(String.valueOf(feedbackId.value()));
    assertThat(JsonPath.<String>read(json, "$.type")).isEqualTo("STORY");
    assertThat(JsonPath.<String>read(json, "$.title")).isEqualTo(TITLE);
    assertThat(JsonPath.<Integer>read(json, "$.priority")).isEqualTo(2);
    List<Map<String, Object>> rows = candidateRows(feedbackId);
    assertThat(rows).hasSize(1);
    Map<String, Object> row = rows.get(0);
    // 応答の ID は文字列で、保存した候補の ID と一致する。テストのスキーマ（ddl-auto）では @Id の SnowflakeId 列が
    // 数値にならないため、JDBC の行ではなく JPA で応答の ID から保存した候補を取得して確かめる
    BacklogCandidate saved =
        entityManager.find(
            BacklogCandidate.class,
            SnowflakeId.of(Long.parseLong(JsonPath.<String>read(json, "$.id"))));
    assertThat(saved).isNotNull();
    assertThat(saved.getFeedbackId()).isEqualTo(feedbackId);
    assertThat(row.get("type")).isEqualTo("STORY");
    assertThat(row.get("title")).isEqualTo(TITLE);
    assertThat(row.get("description")).isEqualTo(DESCRIPTION);
    assertThat(((Number) row.get("priority")).intValue()).isEqualTo(2);
    assertThat(row.get("created_at")).isNotNull();
    assertThat(((Number) row.get("version")).longValue()).isZero();
  }

  @ParameterizedTest(name = "{0} の候補を保存できる")
  @EnumSource(BacklogCandidateType.class)
  @DisplayName("Story・Feature・Epicのいずれの種類でも作成でき、DBにはコード値で保存される（基本フロー3、代替フロー3a・3b、ADR-003）")
  void shouldPersistEveryType(BacklogCandidateType type) throws Exception {
    SnowflakeId feedbackId = givenAddBacklogFeedback();

    MvcResult result = postCandidate(feedbackId, body(PO_ID, type.name(), TITLE, 1));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(candidateRows(feedbackId))
        .singleElement()
        .extracting(row -> row.get("type"))
        .isEqualTo(type.name());
  }

  @Test
  @DisplayName("同じフィードバックから複数の候補を作成でき、どの行も元のフィードバックIDを持つ（INF-SR-07 フィードバックとは多対1、計画R6）")
  void shouldPersistMultipleCandidatesFromSameFeedback() throws Exception {
    SnowflakeId feedbackId = givenAddBacklogFeedback();

    postCandidate(feedbackId, body(PO_ID, "EPIC", "検索体験の刷新", 1));
    postCandidate(feedbackId, body(PO_ID, "STORY", TITLE, 2));

    assertThat(candidateRows(feedbackId))
        .extracting(row -> row.get("type"))
        .containsExactlyInAnyOrder("EPIC", "STORY");
  }

  @Test
  @DisplayName("作成したとき、BacklogCandidateCreated（EVT-SR-010）が1回受信され、候補ID・元のフィードバックID・Review・Sprint・種類・タイトル・優先順位を持つ（後置条件3）")
  void shouldPublishCandidateCreated() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId);
    decide(sprintId, feedbackId, "ADD_BACKLOG");

    MvcResult result = postCandidate(feedbackId, body(PO_ID, "FEATURE", TITLE, 3));

    assertThat(CREATED_EVENTS).hasSize(1);
    BacklogCandidateCreated event = CREATED_EVENTS.get(0);
    assertThat(String.valueOf(event.candidateId().value()))
        .isEqualTo(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.id"));
    assertThat(event.feedbackId()).isEqualTo(feedbackId);
    assertThat(event.sprintReviewId()).isEqualTo(reviewId);
    assertThat(event.sprintId()).isEqualTo(sprintId);
    assertThat(event.type()).isEqualTo(BacklogCandidateType.FEATURE);
    assertThat(event.title()).isEqualTo(TITLE);
    assertThat(event.priority()).isEqualTo(3);
    assertThat(event.createdAt()).isNotNull();
  }

  @Test
  @DisplayName("作成しても、requirementBacklogのbacklog_itemsには書き込まない（spec 実装方針、UC-SR-009 制約1 自動登録禁止）")
  void shouldNotWriteBacklogItems() throws Exception {
    SnowflakeId feedbackId = givenAddBacklogFeedback();
    long before = backlogItemCount();

    MvcResult result = postCandidate(feedbackId, body(PO_ID, "STORY", TITLE, 1));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(backlogItemCount()).isEqualTo(before);
  }

  // ---- 409（前置条件2） ----

  @Test
  @DisplayName("対応方針が未決定のフィードバックのとき、409のProblem Detailsとなり、候補は保存されずイベントも発行されない（前置条件2）")
  void shouldRejectUndecidedFeedback() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId);

    MvcResult result = postCandidate(feedbackId, body(PO_ID, "STORY", TITLE, 1));

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(candidateRows(feedbackId)).isEmpty();
    assertThat(CREATED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("対応方針がADD_BACKLOG以外（保留）のとき、409となり、候補は保存されない（前置条件2）")
  void shouldRejectFeedbackDecidedOtherThanAddBacklog() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId);
    decide(sprintId, feedbackId, "HOLD");

    MvcResult result = postCandidate(feedbackId, body(PO_ID, "STORY", TITLE, 1));

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(candidateRows(feedbackId)).isEmpty();
    assertThat(CREATED_EVENTS).isEmpty();
  }

  // ---- 403・404・400 ----

  @Test
  @DisplayName("チームのSMが作成したとき、403となり、候補は保存されずイベントも発行されない（制約3 POのみ）")
  void shouldRejectScrumMaster() throws Exception {
    SnowflakeId feedbackId = givenAddBacklogFeedback();

    MvcResult result = postCandidate(feedbackId, body(SM_ID, "STORY", TITLE, 1));

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(candidateRows(feedbackId)).isEmpty();
    assertThat(CREATED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別のSprintのSprint ReviewのADD_BACKLOGのフィードバックを指定したとき、404となり、候補は保存されない")
  void shouldRejectFeedbackOfOtherSprintReview() throws Exception {
    startReview(sprintId);
    SnowflakeId otherSprintId = createCompletedSprint();
    SnowflakeId otherReviewId = startReview(otherSprintId);
    SnowflakeId otherFeedback = recordFeedback(otherReviewId);
    decide(otherSprintId, otherFeedback, "ADD_BACKLOG");

    MvcResult result = postCandidate(otherFeedback, body(PO_ID, "STORY", TITLE, 1));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(candidateRows(otherFeedback)).isEmpty();
    assertThat(CREATED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("存在しないフィードバックを指定したとき、404のProblem Detailsとなる")
  void shouldReturnNotFoundWhenFeedbackMissing() throws Exception {
    startReview(sprintId);

    MvcResult result = postCandidate(SnowflakeId.of(nextId++), body(PO_ID, "STORY", TITLE, 1));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(CREATED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("種類に定義にないコード値を指定したとき、400のProblem Detailsとなり、候補は保存されない（ADR-003）")
  void shouldRejectUnknownType() throws Exception {
    SnowflakeId feedbackId = givenAddBacklogFeedback();

    MvcResult result = postCandidate(feedbackId, body(PO_ID, "TASK", TITLE, 1));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(candidateRows(feedbackId)).isEmpty();
    assertThat(CREATED_EVENTS).isEmpty();
  }
}
