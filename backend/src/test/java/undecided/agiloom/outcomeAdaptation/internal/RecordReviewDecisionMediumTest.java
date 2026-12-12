package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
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
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecisionRecorded;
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
 * Reviewの決定事項記録（UC-SR-012）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、記録 API から権限の検証ポート（productDiscovery 側）、
 * sprint_review_decisions と sprint_review_actions への保存、EVT-SR-012 の受信までを通して確かめる。
 *
 * <p>開催中（IN_PROGRESS）へ遷移させる API はまだないため、開催中の状態は DB の status を直接更新して作る
 * （RecordReviewFeedbackMediumTest と同じ方針）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  RecordReviewDecisionMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("Reviewの決定事項記録の統合テスト（UC-SR-012）")
class RecordReviewDecisionMediumTest {

  static final List<ReviewDecisionRecorded> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReviewDecisionRecordedRecorder reviewDecisionRecordedRecorder() {
      return new ReviewDecisionRecordedRecorder();
    }
  }

  static class ReviewDecisionRecordedRecorder {
    @EventListener
    void on(ReviewDecisionRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(980_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(980_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(980_003L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 20);

  private static final String DECISION = "検索結果の並び順は関連度順を既定にする";
  private static final String REASON = "ステークホルダー3名が同じ要望を挙げたため";
  private static final String DISCUSSION = "更新日順を残すかを議論し、切り替えで残すことにした";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private SprintReviewRepository sprintReviewRepository;
  @Autowired private ReviewDecisionRepository reviewDecisionRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 990_000L;

  private SnowflakeId sprintId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SR決定事項統合テスト用プロダクト")
                .description("UC-SR-012")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SR決定事項統合テスト用チーム")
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

  /** Sprint Review の状態を DB で直接設定し、1次キャッシュを捨てて次の読み込みで反映させる。 */
  private void setReviewStatus(String status) {
    entityManager.flush();
    jdbcTemplate.update(
        "UPDATE undecided_ag.sprint_reviews SET status = ? WHERE sprint_id = ?",
        status,
        sprintId.value());
    entityManager.clear();
  }

  private void givenReviewInStatus(String status) {
    startSprintReviewCommandService.execute(new StartSprintReviewCommand(sprintId, PO_ID));
    setReviewStatus(status);
  }

  private void givenInProgressReview() {
    givenReviewInStatus("IN_PROGRESS");
  }

  private static String fullBody(SnowflakeId actorId) {
    return """
        {"actorEmployeeId":"%d",
         "decision":"%s",
         "reason":"%s",
         "discussion":"%s",
         "actions":[
           {"content":"関連度の算出方法を確認する","assignee":"鈴木 開発者","dueDate":"%s"},
           {"content":"顧客へ結果を共有する"}]}
        """
        .formatted(actorId.value(), DECISION, REASON, DISCUSSION, DUE_DATE);
  }

  private static String requiredOnlyBody(SnowflakeId actorId, String decision) {
    return """
        {"actorEmployeeId":"%d","decision":"%s","reason":"%s"}
        """
        .formatted(actorId.value(), decision, REASON);
  }

  private MvcResult postDecision(String targetSprintId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/sprints/" + targetSprintId + "/sprint-review/decisions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult postDecision(String body) throws Exception {
    return postDecision(String.valueOf(sprintId.value()), body);
  }

  /**
   * 保存した Sprint Review の ID。テストのスキーマは Hibernate が生成し、{@code @Id} の SnowflakeId 列は JdbcTemplate で数値として
   * 読めないため、リポジトリから読む。
   */
  private long reviewId() {
    return Objects.requireNonNull(
        sprintReviewRepository.findBySprintId(sprintId).orElseThrow().getId().value());
  }

  private List<Map<String, Object>> decisionsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT decision, reason, discussion, recorded_by, recorded_at"
            + " FROM undecided_ag.sprint_review_decisions WHERE sprint_review_id = ?"
            + " ORDER BY recorded_at",
        reviewId());
  }

  private List<Map<String, Object>> actionsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT a.content, a.assignee, a.due_date, a.sprint_review_id, a.created_at"
            + " FROM undecided_ag.sprint_review_actions a"
            + " JOIN undecided_ag.sprint_review_decisions d ON d.id = a.decision_id"
            + " WHERE d.sprint_review_id = ? ORDER BY a.action_order",
        reviewId());
  }

  private static SnowflakeId responseId(MvcResult result) throws Exception {
    return SnowflakeId.of(
        Long.parseLong(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.id")));
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("POが開催中のReviewに記録したとき、200で返した決定事項がSprint Reviewに紐付けてsprint_review_decisionsに保存される（基本フロー7、後置条件1）")
  void shouldPersistDecisionLinkedToSprintReview() throws Exception {
    givenInProgressReview();

    MvcResult result = postDecision(fullBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> rows = decisionsInDb();
    assertThat(rows).hasSize(1);
    Map<String, Object> row = rows.get(0);
    assertThat(row.get("decision")).isEqualTo(DECISION);
    assertThat(row.get("reason")).isEqualTo(REASON);
    assertThat(row.get("discussion")).isEqualTo(DISCUSSION);
    assertThat(number(row, "recorded_by")).isEqualTo(PO_ID.value());
    assertThat(row.get("recorded_at")).isNotNull();
    // 応答の ID で DB から読み直せる（応答が保存した行を指している）
    entityManager.clear();
    assertThat(reviewDecisionRepository.findById(responseId(result)))
        .hasValueSatisfying(
            decision ->
                assertThat(decision.getSprintReviewId()).isEqualTo(SnowflakeId.of(reviewId())));
  }

  @Test
  @DisplayName("継続確認事項を指定したとき、入力した順でsprint_review_actionsに保存され、担当者・期限の省略はNULLになる（基本フロー4・5、INF-SR-09）")
  void shouldPersistActionsInOrder() throws Exception {
    givenInProgressReview();

    MvcResult result = postDecision(fullBody(SM_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> actions = actionsInDb();
    assertThat(actions)
        .extracting(r -> r.get("content"))
        .containsExactly("関連度の算出方法を確認する", "顧客へ結果を共有する");
    assertThat(actions).extracting(r -> r.get("assignee")).containsExactly("鈴木 開発者", null);
    assertThat(((Date) Objects.requireNonNull(actions.get(0).get("due_date"))).toLocalDate())
        .isEqualTo(DUE_DATE);
    assertThat(actions.get(1).get("due_date")).isNull();
    assertThat(actions).extracting(r -> number(r, "sprint_review_id")).containsOnly(reviewId());
    assertThat(actions).extracting(r -> r.get("created_at")).doesNotContainNull();
    // 応答も継続確認事項を入力した順で返す
    assertThat(
            JsonPath.<List<String>>read(
                result.getResponse().getContentAsString(), "$.actions[*].content"))
        .containsExactly("関連度の算出方法を確認する", "顧客へ結果を共有する");
  }

  @Test
  @DisplayName("保存した決定事項をリポジトリから読み直したとき、継続確認事項が入力した順で復元される")
  void shouldRestoreActionsInOrder() throws Exception {
    givenInProgressReview();

    MvcResult result = postDecision(fullBody(PO_ID));
    entityManager.clear();

    assertThat(reviewDecisionRepository.findById(responseId(result)))
        .hasValueSatisfying(
            decision -> {
              assertThat(decision.getActions())
                  .extracting(ReviewAction::getContent)
                  .containsExactly("関連度の算出方法を確認する", "顧客へ結果を共有する");
              assertThat(decision.getActions())
                  .extracting(ReviewAction::getDueDate)
                  .containsExactly(DUE_DATE, null);
            });
  }

  @Test
  @DisplayName("継続確認事項・議論内容を省略したとき、決定事項だけが保存されsprint_review_actionsの行はない（代替フロー4a）")
  void shouldPersistDecisionWithoutActions() throws Exception {
    givenInProgressReview();

    MvcResult result = postDecision(requiredOnlyBody(PO_ID, DECISION));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> rows = decisionsInDb();
    assertThat(rows).hasSize(1);
    assertThat(rows.get(0).get("discussion")).isNull();
    assertThat(actionsInDb()).isEmpty();
    assertThat(
            JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$.actions"))
        .isEmpty();
  }

  @Test
  @DisplayName("同じReviewに2回記録したとき、2件の決定事項が別々の行・別々のIDで保存される（代替フロー2a）")
  void shouldKeepEachDecisionAsSeparateRow() throws Exception {
    givenInProgressReview();

    MvcResult first = postDecision(requiredOnlyBody(PO_ID, "1件目の決定"));
    MvcResult second = postDecision(requiredOnlyBody(SM_ID, "2件目の決定"));

    assertThat(first.getResponse().getStatus()).isEqualTo(200);
    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    assertThat(responseId(first)).isNotEqualTo(responseId(second));
    assertThat(decisionsInDb())
        .extracting(r -> r.get("decision"))
        .containsExactlyInAnyOrder("1件目の決定", "2件目の決定");
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  @Test
  @DisplayName("記録したとき、ReviewDecisionRecorded（EVT-SR-012）が1回受信され、決定事項IDと継続確認事項のIDは保存した行と一致する（後置条件2、制約2）")
  void shouldPublishReviewDecisionRecorded() throws Exception {
    givenInProgressReview();

    MvcResult result = postDecision(fullBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ReviewDecisionRecorded event = RECORDED_EVENTS.get(0);
    assertThat(event.decisionId()).isEqualTo(responseId(result));
    assertThat(event.sprintReviewId()).isEqualTo(SnowflakeId.of(reviewId()));
    assertThat(event.sprintId()).isEqualTo(sprintId);
    assertThat(event.decision()).isEqualTo(DECISION);
    assertThat(event.reason()).isEqualTo(REASON);
    assertThat(event.discussion()).isEqualTo(DISCUSSION);
    assertThat(event.recordedBy()).isEqualTo(PO_ID);
    assertThat(event.actions())
        .extracting(ReviewDecisionRecorded.Action::content)
        .containsExactly("関連度の算出方法を確認する", "顧客へ結果を共有する");
    entityManager.clear();
    assertThat(reviewDecisionRepository.findById(event.decisionId()))
        .hasValueSatisfying(
            decision ->
                assertThat(event.actions())
                    .extracting(ReviewDecisionRecorded.Action::actionId)
                    .containsExactlyElementsOf(
                        decision.getActions().stream().map(ReviewAction::getId).toList()));
  }

  // ---- 拒否 ----

  @Test
  @DisplayName("チームの開発者が記録したとき、403となり、決定事項・継続確認事項・イベントは増えない（関連アクターはPO・SM）")
  void shouldRejectDeveloper() throws Exception {
    givenInProgressReview();

    MvcResult result = postDecision(fullBody(DEVELOPER_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(decisionsInDb()).isEmpty();
    assertThat(actionsInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("準備完了（開催中でない）のReviewに記録したとき、409となり、決定事項・イベントは増えない（前置条件「実施中」）")
  void shouldRejectWhenNotInProgress() throws Exception {
    givenReviewInStatus("PREPARED");

    MvcResult result = postDecision(fullBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(decisionsInDb()).isEmpty();
    assertThat(actionsInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintに記録したとき、404となる")
  void shouldReturnNotFoundWhenNotStarted() throws Exception {
    MvcResult result = postDecision(fullBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("存在しないSprintに記録したとき、404となる")
  void shouldReturnNotFoundWhenSprintMissing() throws Exception {
    MvcResult result = postDecision("999999999", fullBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("決定理由が空白のとき、400となり、決定事項・イベントは増えない（制約1）")
  void shouldRejectBlankReason() throws Exception {
    givenInProgressReview();

    MvcResult result =
        postDecision(
            """
            {"actorEmployeeId":"%d","decision":"%s","reason":" "}
            """
                .formatted(PO_ID.value(), DECISION));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(decisionsInDb()).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
