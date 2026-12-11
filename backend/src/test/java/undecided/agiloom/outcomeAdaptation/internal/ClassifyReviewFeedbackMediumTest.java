package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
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
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackCategory;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackClassified;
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
 * フィードバックの分類（UC-SR-008）の統合テスト。
 *
 * <p>実際の ScrumTeam・Sprint を保存し、分類 API から PO の判定ポート（productDiscovery 側）、sprint_review_feedbacks の
 * 分類・分類日時・version の更新、EVT-SR-008 の受信までを通して確かめる。未分類のフィードバック一覧の API も、分類済み・
 * 未分類・別の Sprint Review のフィードバックを混ぜて確かめる。
 *
 * <p>UC-SR-008 は Sprint Review の状態を前置条件にしないため、開始直後（準備中）の Review にリポジトリ経由で記録した
 * フィードバックを分類する。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  ClassifyReviewFeedbackMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("フィードバック分類の統合テスト（UC-SR-008）")
class ClassifyReviewFeedbackMediumTest {

  static final List<ReviewFeedbackClassified> CLASSIFIED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReviewFeedbackClassifiedRecorder reviewFeedbackClassifiedRecorder() {
      return new ReviewFeedbackClassifiedRecorder();
    }
  }

  static class ReviewFeedbackClassifiedRecorder {
    @EventListener
    void on(ReviewFeedbackClassified event) {
      CLASSIFIED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(980_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(980_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(980_003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(980_009L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 0);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StartSprintReviewCommandService startSprintReviewCommandService;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private SprintReviewRepository sprintReviewRepository;
  @Autowired private ReviewFeedbackRepository reviewFeedbackRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 990_000L;

  private SnowflakeId sprintId;

  @BeforeEach
  void setUp() {
    CLASSIFIED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    sprintId = createCompletedSprint();
  }

  private SnowflakeId createTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("SRフィードバック分類統合テスト用プロダクト")
                .description("UC-SR-008")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    SnowflakeId teamId = SnowflakeId.of(nextId++);
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(teamId)
            .name("SRフィードバック分類統合テスト用チーム")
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

  private static String body(SnowflakeId actorId, List<SnowflakeId> feedbackIds, String category) {
    String ids =
        String.join(
            ",", feedbackIds.stream().map(id -> "\"" + id.value() + "\"").toList());
    return """
        {"actorEmployeeId":"%d","feedbackIds":[%s],"category":"%s"}
        """
        .formatted(actorId.value(), ids, category);
  }

  private MvcResult putClassification(String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/sprints/"
                            + sprintId.value()
                            + "/sprint-review/feedbacks/classification")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の更新を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult getUnclassified(SnowflakeId targetSprintId) throws Exception {
    entityManager.flush();
    entityManager.clear();
    return mockMvc
        .perform(
            MockMvcRequestBuilders.get(
                "/api/v1/sprints/" + targetSprintId.value() + "/sprint-review/feedbacks/unclassified"))
        .andReturn();
  }

  /**
   * フィードバックの行を内容ごとに返す。{@code @Id} の SnowflakeId 列は JdbcTemplate で数値として扱えないため、内容で行を
   * 区別する。
   */
  private Map<String, Object> rowOf(String content) {
    return jdbcTemplate.queryForMap(
        "SELECT category, classified_at, version FROM undecided_ag.sprint_review_feedbacks"
            + " WHERE content = ?",
        content);
  }

  private static long version(Map<String, Object> row) {
    return ((Number) Objects.requireNonNull(row.get("version"))).longValue();
  }

  // ---- 分類（PUT） ----

  @Test
  @DisplayName("POが1件を分類したとき、200で分類したフィードバックを返し、DBにはコード値・分類日時が保存されversionが増える（基本フロー5〜7）")
  void shouldPersistClassification() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);
    long versionBefore = version(rowOf("要望A"));

    MvcResult result = putClassification(body(PO_ID, List.of(feedbackId), "BUG"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].id"))
        .containsExactly(String.valueOf(feedbackId.value()));
    assertThat(JsonPath.<List<String>>read(json, "$[*].category")).containsExactly("BUG");
    Map<String, Object> row = rowOf("要望A");
    // 日本語ラベル（不具合）ではなくコード値で保存する（ADR-003）
    assertThat(row.get("category")).isEqualTo("BUG");
    assertThat(row.get("classified_at")).isNotNull();
    assertThat(version(row)).isEqualTo(versionBefore + 1);
  }

  @Test
  @DisplayName("複数のフィードバックを一括分類したとき、指定したものだけが同じ分類で保存され、指定しなかったものは未分類のまま（代替フロー2a）")
  void shouldPersistBulkClassification() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId first = recordFeedback(reviewId, "要望A", RECORDED_AT);
    SnowflakeId second = recordFeedback(reviewId, "要望B", RECORDED_AT.plusMinutes(1));
    recordFeedback(reviewId, "要望C", RECORDED_AT.plusMinutes(2));

    MvcResult result = putClassification(body(PO_ID, List.of(second, first), "UI_UX"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<String>>read(result.getResponse().getContentAsString(), "$[*].id"))
        .containsExactly(String.valueOf(second.value()), String.valueOf(first.value()));
    assertThat(rowOf("要望A").get("category")).isEqualTo("UI_UX");
    assertThat(rowOf("要望B").get("category")).isEqualTo("UI_UX");
    assertThat(rowOf("要望C").get("category")).isNull();
  }

  @Test
  @DisplayName("一括分類したとき、ReviewFeedbackClassified（EVT-SR-008）がフィードバックごとに受信され、分類・分類者・分類日時を持つ（後置条件2）")
  void shouldPublishReviewFeedbackClassified() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId first = recordFeedback(reviewId, "要望A", RECORDED_AT);
    SnowflakeId second = recordFeedback(reviewId, "要望B", RECORDED_AT.plusMinutes(1));

    putClassification(body(PO_ID, List.of(first, second), "NEW_FEATURE"));

    assertThat(CLASSIFIED_EVENTS)
        .extracting(ReviewFeedbackClassified::feedbackId)
        .containsExactlyInAnyOrder(first, second);
    for (ReviewFeedbackClassified event : CLASSIFIED_EVENTS) {
      assertThat(event.category()).isEqualTo(ReviewFeedbackCategory.NEW_FEATURE);
      assertThat(event.sprintReviewId()).isEqualTo(reviewId);
      assertThat(event.sprintId()).isEqualTo(sprintId);
      assertThat(event.classifiedBy()).isEqualTo(PO_ID);
      assertThat(event.classifiedAt()).isNotNull();
    }
  }

  @Test
  @DisplayName("チームのSMが分類したとき、403となり、分類は保存されずイベントも発行されない（制約2 POのみ）")
  void shouldRejectScrumMaster() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result = putClassification(body(SM_ID, List.of(feedbackId), "BUG"));

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(rowOf("要望A").get("category")).isNull();
    assertThat(CLASSIFIED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("一括分類に存在しないフィードバックが含まれるとき、404となり、存在するフィードバックも分類されない")
  void shouldRejectBulkWithMissingFeedback() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result =
        putClassification(body(PO_ID, List.of(feedbackId, SnowflakeId.of(nextId++)), "BUG"));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(rowOf("要望A").get("category")).isNull();
    assertThat(CLASSIFIED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別のSprintのSprint Reviewのフィードバックを指定したとき、404となり、そのフィードバックは分類されない")
  void shouldRejectFeedbackOfOtherSprintReview() throws Exception {
    startReview(sprintId);
    SnowflakeId otherSprintId = createCompletedSprint();
    SnowflakeId otherReviewId = startReview(otherSprintId);
    SnowflakeId otherFeedback = recordFeedback(otherReviewId, "別Sprintの要望", RECORDED_AT);

    MvcResult result = putClassification(body(PO_ID, List.of(otherFeedback), "BUG"));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(rowOf("別Sprintの要望").get("category")).isNull();
    assertThat(CLASSIFIED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("分類に日本語の表示ラベルを指定したとき、400となり、分類は保存されない（制約1、ADR-003）")
  void shouldRejectLabelAsCategory() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    SnowflakeId feedbackId = recordFeedback(reviewId, "要望A", RECORDED_AT);

    MvcResult result =
        putClassification(body(PO_ID, List.of(feedbackId), ReviewFeedbackCategory.BUG.label()));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(rowOf("要望A").get("category")).isNull();
    assertThat(CLASSIFIED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintで分類したとき、404となる")
  void shouldReturnNotFoundWhenReviewNotStarted() throws Exception {
    MvcResult result = putClassification(body(PO_ID, List.of(SnowflakeId.of(nextId++)), "BUG"));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(CLASSIFIED_EVENTS).isEmpty();
  }

  // ---- 未分類のフィードバック一覧（GET、基本フロー2） ----

  @Test
  @DisplayName("未分類のフィードバック一覧は、対象Sprint Reviewの未分類のものだけを記録日時の順に、補足・関連・添付資料とともに返す")
  void shouldReturnOnlyUnclassifiedFeedbacksOfTheReview() throws Exception {
    SnowflakeId reviewId = startReview(sprintId);
    // 記録日時の順と保存の順を変えて、並び順が記録日時で決まることを確かめる
    SnowflakeId later = recordFeedback(reviewId, "後の要望", RECORDED_AT.plusMinutes(10));
    SnowflakeId earlier = recordFeedback(reviewId, "先の要望", RECORDED_AT);
    SnowflakeId classified = recordFeedback(reviewId, "分類済みの要望", RECORDED_AT.plusMinutes(5));
    putClassification(body(PO_ID, List.of(classified), "QUESTION"));
    SnowflakeId otherReviewId = startReview(createCompletedSprint());
    recordFeedback(otherReviewId, "別Sprintの要望", RECORDED_AT.plusMinutes(1));

    MvcResult result = getUnclassified(sprintId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$[*].id"))
        .containsExactly(String.valueOf(earlier.value()), String.valueOf(later.value()));
    assertThat(JsonPath.<String>read(json, "$[0].content")).isEqualTo("先の要望");
    assertThat(JsonPath.<String>read(json, "$[0].speaker")).isEqualTo("顧客 花子");
    assertThat(JsonPath.<String>read(json, "$[0].supplement")).isEqualTo("補足：先の要望");
    assertThat(JsonPath.<List<String>>read(json, "$[0].relatedItems[*].itemId"))
        .containsExactly("3001");
    assertThat(JsonPath.<List<String>>read(json, "$[0].attachments"))
        .containsExactly("https://example.com/先の要望.pdf");
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないSprintの未分類のフィードバック一覧は404となる")
  void unclassifiedShouldReturnNotFoundWhenReviewNotStarted() throws Exception {
    MvcResult result = getUnclassified(sprintId);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
  }
}
