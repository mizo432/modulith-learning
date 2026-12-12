package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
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
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionDecided;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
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
 * フィードバックの対応方針の決定（UC-SR-009）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、決定 API から PO の判定ポート（productDiscovery 側）、
 * sprint_review_feedback_dispositions への保存・決め直し、EVT-SR-009 の受信、未評価のフィードバック一覧までを通して確かめる。
 *
 * <p>UC-SR-009 は Sprint Review の状態も分類の完了も前置条件にしないため、開始直後（準備中）の Review にリポジトリ経由で
 * 記録した未分類のフィードバックに対応方針を決定する。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  DecideReviewFeedbackDispositionMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("フィードバックの対応方針決定の統合テスト（UC-SR-009）")
class DecideReviewFeedbackDispositionMediumTest {

  static final List<ReviewFeedbackDispositionDecided> DECIDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReviewFeedbackDispositionDecidedRecorder reviewFeedbackDispositionDecidedRecorder() {
      return new ReviewFeedbackDispositionDecidedRecorder();
    }
  }

  static class ReviewFeedbackDispositionDecidedRecorder {
    @EventListener
    void on(ReviewFeedbackDispositionDecided event) {
      DECIDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(981_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(981_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(981_003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(981_009L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final String REASON = "Product Goal の検索体験の改善に直結するため";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private ReviewFeedbackRepository reviewFeedbackRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 991_000L;

  private SnowflakeId sprintId;

  @BeforeEach
  void setUp() {
    DECIDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SRフィードバック対応方針統合テスト用プロダクト")
                .description("UC-SR-009")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SRフィードバック対応方針統合テスト用チーム")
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

  /** 対象 Sprint の Sprint Review を開始し、その ID を返す。 */
  private SnowflakeId startReview(SnowflakeId targetSprintId) {
    return startSprintReviewCommandService.execute(
        new StartSprintReviewCommand(targetSprintId, PO_ID));
  }

  /** Sprint Review にフィードバックを記録する（記録の API は開催中の状態が必要なため、リポジトリで保存する）。 */
  private SnowflakeId recordFeedback(
      SnowflakeId sprintReviewId, String content, LocalDateTime recordedAt) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    reviewFeedbackRepository.save(
        ReviewFeedback.record(
            id,
            sprintReviewId,
            content,
            "顧客 花子",
            "補足：" + content,
            List.of(
                new ReviewFeedbackRelatedItem(
                    ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L))),
            List.of("https://example.com/" + content + ".pdf"),
            STAKEHOLDER_ID,
            recordedAt));
    entityManager.flush();
    return id;
  }

  private static String body(
      SnowflakeId actorId,
      String disposition,
      @Nullable String reason,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems) {
    StringBuilder json =
        new StringBuilder()
            .append("{\"actorEmployeeId\":\"")
            .append(actorId.value())
            .append("\",\"disposition\":\"")
            .append(disposition)
            .append('"');
    if (reason != null) {
      json.append(",\"reason\":\"").append(reason).append('"');
    }
    if (confirmationTarget != null) {
      json.append(",\"confirmationTarget\":\"").append(confirmationTarget).append('"');
    }
    if (confirmationItems != null) {
      json.append(",\"confirmationItems\":\"").append(confirmationItems).append('"');
    }
    return json.append('}').toString();
  }

  private static String body(SnowflakeId actorId, String disposition, String reason) {
    return body(actorId, disposition, reason, null, null);
  }

  private MvcResult putDisposition(SnowflakeId feedbackId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/sprints/"
                            + sprintId.value()
                            + "/sprint-review/feedbacks/"
                            + feedbackId.value()
                            + "/disposition")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult getUndecided(SnowflakeId targetSprintId) throws Exception {
    entityManager.flush();
    entityManager.clear();
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get(
                "/api/v1/sprints/" + targetSprintId.value() + "/sprint-review/feedbacks/undecided"))
        .andReturn();
  }

  /** フィードバックに対する対応方針の行（feedback_id は {@code @Id} でないため数値で照会できる）。 */
  private List<Map<String, Object>> dispositionRows(SnowflakeId feedbackId) {
    return jdbcTemplate.queryForList(
        "SELECT disposition, reason, confirmation_target, confirmation_items, decided_by,"
            + " created_at, updated_at, version"
            + " FROM undecided_ag.sprint_review_feedback_dispositions WHERE feedback_id = ?",
        feedbackId.value());
  }

  private Map<String, Object> singleDispositionRow(SnowflakeId feedbackId) {
    List<Map<String, Object>> rows = dispositionRows(feedbackId);
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  // ---- 決定（PUT） ----

  @Test
  @DisplayName("POが対応方針を決定したとき、200で決定した対応方針を返し、DBにはコード値・判断理由・判断者・作成日時が保存される（基本フロー6〜9）")
  void shouldPersistDisposition() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result = putDisposition(feedbackId, body(PO_ID, "ADD_BACKLOG", REASON));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.feedbackId"))
        .isEqualTo(String.valueOf(feedbackId.value()));
    assertThat(JsonPath.<String>read(json, "$.disposition")).isEqualTo("ADD_BACKLOG");
    assertThat(JsonPath.<String>read(json, "$.reason")).isEqualTo(REASON);
    assertThat(JsonPath.<String>read(json, "$.decidedBy")).isEqualTo(String.valueOf(PO_ID.value()));
    Map<String, Object> row = singleDispositionRow(feedbackId);
    // 日本語ラベル（バックログに追加）ではなくコード値で保存する（ADR-003）
    assertThat(row.get("disposition")).isEqualTo("ADD_BACKLOG");
    assertThat(row.get("reason")).isEqualTo(REASON);
    assertThat(((Number) row.get("decided_by")).longValue()).isEqualTo(PO_ID.value());
    assertThat(row.get("created_at")).isNotNull();
    assertThat(row.get("updated_at")).isNull();
    assertThat(row.get("confirmation_target")).isNull();
    assertThat(row.get("confirmation_items")).isNull();
  }

  @Test
  @DisplayName("追加情報を確認（NEED_INFO）を決定したとき、確認対象者と確認事項が保存され応答にも含まれる（代替フロー6b 保留状態）")
  void shouldPersistNeedInfoWithConfirmation() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result =
        putDisposition(
            feedbackId, body(PO_ID, "NEED_INFO", REASON, "顧客 花子", "対象画面と関連度の判断基準"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<String>read(json, "$.confirmationTarget")).isEqualTo("顧客 花子");
    assertThat(JsonPath.<String>read(json, "$.confirmationItems")).isEqualTo("対象画面と関連度の判断基準");
    Map<String, Object> row = singleDispositionRow(feedbackId);
    assertThat(row.get("disposition")).isEqualTo("NEED_INFO");
    assertThat(row.get("confirmation_target")).isEqualTo("顧客 花子");
    assertThat(row.get("confirmation_items")).isEqualTo("対象画面と関連度の判断基準");
  }

  @Test
  @DisplayName("決め直したとき、行は1件のままIDと作成日時を保ち、方針・理由を上書きして更新日時を設定し、NEED_INFOの確認項目はnullになる（INF-SR-06 単一性、設計判断D2・D6）")
  void shouldRedecideInSameRow() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);
    MvcResult first =
        putDisposition(feedbackId, body(PO_ID, "NEED_INFO", "背景が不明なため", "顧客 花子", "利用場面"));
    Object createdAt = singleDispositionRow(feedbackId).get("created_at");

    MvcResult second = putDisposition(feedbackId, body(PO_ID, "NO_ACTION", "現行の並び順で十分なため"));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<String>read(second.getResponse().getContentAsString(), "$.id"))
        .isEqualTo(JsonPath.<String>read(first.getResponse().getContentAsString(), "$.id"));
    Map<String, Object> row = singleDispositionRow(feedbackId);
    assertThat(row.get("disposition")).isEqualTo("NO_ACTION");
    assertThat(row.get("reason")).isEqualTo("現行の並び順で十分なため");
    assertThat(row.get("created_at")).isEqualTo(createdAt);
    assertThat(row.get("updated_at")).isNotNull();
    assertThat(row.get("confirmation_target")).isNull();
    assertThat(row.get("confirmation_items")).isNull();
  }

  @Test
  @DisplayName("初回の決定と決め直しのたびに、ReviewFeedbackDispositionDecided（EVT-SR-009）が受信され、方針・理由・判断者・Review・Sprintを持つ（後置条件3）")
  void shouldPublishDispositionDecidedEachTime() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    putDisposition(feedbackId, body(PO_ID, "HOLD", REASON));
    putDisposition(feedbackId, body(PO_ID, "INVESTIGATE", "追加調査が必要なため"));

    assertThat(DECIDED_EVENTS)
        .extracting(ReviewFeedbackDispositionDecided::disposition)
        .containsExactly(
            ReviewFeedbackDispositionType.HOLD, ReviewFeedbackDispositionType.INVESTIGATE);
    assertThat(DECIDED_EVENTS)
        .extracting(ReviewFeedbackDispositionDecided::dispositionId)
        .doesNotContainNull()
        .containsOnly(DECIDED_EVENTS.get(0).dispositionId());
    for (ReviewFeedbackDispositionDecided event : DECIDED_EVENTS) {
      assertThat(event.feedbackId()).isEqualTo(feedbackId);
      assertThat(event.sprintReviewId()).isEqualTo(reviewId);
      assertThat(event.sprintId()).isEqualTo(sprintId);
      assertThat(event.decidedBy()).isEqualTo(PO_ID);
      assertThat(event.decidedAt()).isNotNull();
    }
    assertThat(DECIDED_EVENTS.get(1).reason()).isEqualTo("追加調査が必要なため");
  }

  @Test
  @DisplayName("判断理由が空白のとき、400となり、対応方針は保存されずイベントも発行されない（基本フロー7、制約2）")
  void shouldRejectBlankReason() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result = putDisposition(feedbackId, body(PO_ID, "NO_ACTION", " "));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(dispositionRows(feedbackId)).isEmpty();
    assertThat(DECIDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("NEED_INFOで確認事項がないとき、400となり、対応方針は保存されない（代替フロー6b）")
  void shouldRejectNeedInfoWithoutItems() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result =
        putDisposition(feedbackId, body(PO_ID, "NEED_INFO", REASON, "顧客 花子", null));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(dispositionRows(feedbackId)).isEmpty();
    assertThat(DECIDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("対応方針に日本語の表示ラベルを指定したとき、400となり、対応方針は保存されない（INF-SR-13、ADR-003）")
  void shouldRejectLabelAsDisposition() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result =
        putDisposition(
            feedbackId, body(PO_ID, ReviewFeedbackDispositionType.ADD_BACKLOG.label(), REASON));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(dispositionRows(feedbackId)).isEmpty();
    assertThat(DECIDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("チームのSMが決定したとき、403となり、対応方針は保存されずイベントも発行されない（制約3 POのみ）")
  void shouldRejectScrumMaster() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result = putDisposition(feedbackId, body(SM_ID, "HOLD", REASON));

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(dispositionRows(feedbackId)).isEmpty();
    assertThat(DECIDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別のSprintのSprint Reviewのフィードバックを指定したとき、404となり、そのフィードバックに対応方針は保存されない")
  void shouldRejectFeedbackOfOtherSprintReview() throws Exception {
    startReview(sprintId);
    SnowflakeId otherReviewId = startReview(createCompletedSprint());
    SnowflakeId otherFeedback = recordFeedback(otherReviewId, "別Sprintの要望", RECORDED_AT);

    MvcResult result = putDisposition(otherFeedback, body(PO_ID, "HOLD", REASON));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(dispositionRows(otherFeedback)).isEmpty();
    assertThat(DECIDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintで決定したとき、404となる")
  void shouldReturnNotFoundWhenReviewNotStarted() throws Exception {
    MvcResult result = putDisposition(SnowflakeId.of(nextId++), body(PO_ID, "HOLD", REASON));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(DECIDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("読み込んだ対応方針のversionが別の更新で進んでいたとき、決め直しは409となり、理由は対応方針の競合を示す（同時の決め直し、設計判断D9）")
  void shouldRejectStaleRedecision() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);
    putDisposition(feedbackId, body(PO_ID, "HOLD", REASON));
    // 別のトランザクションが先に決め直したことを、DB の version だけを進めて再現する。
    // 永続化コンテキストには読み込んだときの version の対応方針が残る
    jdbcTemplate.update(
        "UPDATE undecided_ag.sprint_review_feedback_dispositions SET version = version + 1"
            + " WHERE feedback_id = ?",
        feedbackId.value());

    // 楽観ロック違反の後はトランザクションが中断されるため、このテストの最後の操作にする
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/sprints/"
                            + sprintId.value()
                            + "/sprint-review/feedbacks/"
                            + feedbackId.value()
                            + "/disposition")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(PO_ID, "NO_ACTION", "現行の並び順で十分なため")))
            .andReturn();

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    String detail = JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
    // 既存の Sprint Review・フィードバックの競合の理由と区別できる、対応方針の競合を示す理由を返す
    assertThat(detail)
        .containsIgnoringCase("disposition")
        .doesNotContain("Sprint Review")
        .isNotEqualTo("Review feedback was updated by another request");
  }

  // ---- 未評価のフィードバック一覧（GET、基本フロー2） ----

  @Test
  @DisplayName("未評価のフィードバック一覧は、対象Sprint Reviewで対応方針が未決定のものだけを記録日時の順に、補足・関連・添付資料とともに返す")
  void shouldReturnOnlyUndecidedFeedbacksOfTheReview() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    // 記録日時の順と保存の順を変えて、並び順が記録日時で決まることを確かめる
    SnowflakeId later = recordFeedback(reviewId, "後の要望", RECORDED_AT.plusMinutes(10));
    SnowflakeId earlier = recordFeedback(reviewId, "先の要望", RECORDED_AT);
    SnowflakeId decided = recordFeedback(reviewId, "決定済みの要望", RECORDED_AT.plusMinutes(5));
    putDisposition(decided, body(PO_ID, "HOLD", REASON));
    SnowflakeId otherReviewId = startReview(createCompletedSprint());
    recordFeedback(otherReviewId, "別Sprintの要望", RECORDED_AT.plusMinutes(1));

    MvcResult result = getUndecided(sprintId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].id"))
        .containsExactly(String.valueOf(earlier.value()), String.valueOf(later.value()));
    assertThat(JsonPath.<String>read(json, "$[0].content")).isEqualTo("先の要望");
    assertThat(JsonPath.<String>read(json, "$[0].supplement")).isEqualTo("補足：先の要望");
    assertThat(JsonPath.<List<String>>read(json, "$[0].relatedItems[*].itemId"))
        .containsExactly("3001");
    assertThat(JsonPath.<List<String>>read(json, "$[0].attachments"))
        .containsExactly("https://example.com/先の要望.pdf");
  }

  @Test
  @DisplayName("NEED_INFO（保留状態）に決定したフィードバックも、対応方針が決定済みのため未評価一覧には含めない")
  void undecidedShouldExcludeNeedInfo() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId pending = recordFeedback(reviewId, "確認中の要望", RECORDED_AT);
    SnowflakeId undecided = recordFeedback(reviewId, "未評価の要望", RECORDED_AT.plusMinutes(1));
    putDisposition(pending, body(PO_ID, "NEED_INFO", REASON, "顧客 花子", "利用場面"));

    MvcResult result = getUndecided(sprintId);

    assertThat(JsonPath.<List<String>>read(result.getResponse().getContentAsString(), "$[*].id"))
        .containsExactly(String.valueOf(undecided.value()));
  }

  @Test
  @DisplayName("Sprint Reviewにフィードバックが1件もないとき、未評価のフィードバック一覧は200で空の一覧を返す")
  void undecidedShouldReturnEmptyWhenNoFeedback() throws Exception {
    startReview(sprintId);

    MvcResult result = getUndecided(sprintId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintの未評価のフィードバック一覧は404となる")
  void undecidedShouldReturnNotFoundWhenReviewNotStarted() throws Exception {
    MvcResult result = getUndecided(sprintId);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
  }
}
