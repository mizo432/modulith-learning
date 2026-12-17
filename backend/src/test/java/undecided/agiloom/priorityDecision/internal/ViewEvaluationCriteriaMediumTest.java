package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaDefined;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaUpdated;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準の参照（UC-PR-003 評価基準を参照する）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam を用意し、定義 API（POST、UC-PR-001）で評価基準を定義した後、参照 API（GET）からクエリサービス、
 * evaluation_criteria・evaluation_criterion_items の読み込み、RFC 9457 の例外変換までを通して確かめる。参照は全ユーザーに許す
 * （UC 制約1）ため、要求に操作者を含めない。参照で行が変わらないこと・イベントを発行しないこと（UC 関連イベントなし）も確かめる。
 * テストの準備のためだけに他モジュールのリポジトリを使う（UpdateEvaluationCriteriaMediumTest と同じ方法）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  ViewEvaluationCriteriaMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("評価基準の参照の統合テスト（UC-PR-003）")
class ViewEvaluationCriteriaMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    EvaluationCriteriaEventRecorder evaluationCriteriaEventRecorder() {
      return new EvaluationCriteriaEventRecorder();
    }
  }

  static class EvaluationCriteriaEventRecorder {
    @EventListener
    void on(EvaluationCriteriaDefined event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(EvaluationCriteriaUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_180_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_180_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_180_003L);
  private static final LocalDateTime PRODUCT_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final String REMARKS = "四半期ごとに見直す";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private EvaluationCriteriaRepository evaluationCriteriaRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_800_000L;

  private SnowflakeId productId;

  @BeforeEach
  void setUp() throws Exception {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    productId = createProductWithTeam();
    MvcResult defined = define(productId);
    assertThat(defined.getResponse().getStatus()).isEqualTo(201);
    RECORDED_EVENTS.clear();
  }

  private Product createProduct() {
    return productRepository.save(
        Product.builder()
            .id(SnowflakeId.of(nextId++))
            .name("PR評価基準参照統合テスト用プロダクト")
            .description("UC-PR-003")
            .status(ProductStatus.ACTIVE)
            .createdAt(PRODUCT_CREATED_AT)
            .updatedAt(PRODUCT_CREATED_AT)
            .build());
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product = createProduct();
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("PR評価基準参照統合テスト用チーム")
            .businessDomain("テスト領域")
            .poEmployeeId(PO_ID)
            .poName("PO")
            .smEmployeeId(SM_ID)
            .smName("SM")
            .memberEmployeeIds(List.of(PO_ID, SM_ID, DEVELOPER_ID))
            .product(product)
            .createdAt(PRODUCT_CREATED_AT)
            .updatedAt(PRODUCT_CREATED_AT)
            .build());
    return product.getId();
  }

  private static String item(String category, String name, String weight) {
    return "{\"category\":\"%s\",\"name\":\"%s\",\"weight\":%s}".formatted(category, name, weight);
  }

  /** UC-PR-001 で定義する評価基準（40 + 20 + 25 + 15、備考あり）を PO が定義する。 */
  private MvcResult define(SnowflakeId targetProductId) throws Exception {
    String body =
        "{\"actorEmployeeId\":\"%d\",\"remarks\":\"%s\",\"items\":[%s]}"
            .formatted(
                PO_ID.value(),
                REMARKS,
                String.join(
                    ",",
                    item("VALUE", "顧客価値", "40"),
                    item("KANO", "Kano分類", "20"),
                    item("RISK", "技術リスク", "25"),
                    item("COST", "開発コスト", "15")));
    return send(
        MockMvcRequestBuilders.post(
            "/api/v1/products/" + targetProductId.value() + "/evaluation-criteria"),
        body);
  }

  /** UC-PR-002 で評価項目を並べ替え、重みを変える（コスト 40・価値 30・リスク 10・Kano 20）。 */
  private MvcResult update() throws Exception {
    String body =
        "{\"actorEmployeeId\":\"%d\",\"reason\":\"コストを重視する\",\"items\":[%s]}"
            .formatted(
                PO_ID.value(),
                String.join(
                    ",",
                    item("COST", "開発コスト", "40"),
                    item("VALUE", "顧客価値", "30"),
                    item("RISK", "技術リスク", "10"),
                    item("KANO", "Kano分類", "20")));
    return send(
        MockMvcRequestBuilders.put("/api/v1/products/" + productId.value() + "/evaluation-criteria"),
        body);
  }

  private MvcResult send(MockHttpServletRequestBuilder request, String body) throws Exception {
    MvcResult result =
        mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    // JdbcTemplate は Hibernate の未反映の変更を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  /** 操作者を含めずに参照する。永続化コンテキストのキャッシュではなく DB から読むよう、送る前に反映してから消去する。 */
  private MvcResult get(String targetProductId) throws Exception {
    entityManager.flush();
    entityManager.clear();
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.get(
                    "/api/v1/products/" + targetProductId + "/evaluation-criteria"))
            .andReturn();
    entityManager.flush();
    return result;
  }

  private MvcResult get(SnowflakeId targetProductId) throws Exception {
    return get(String.valueOf(targetProductId.value()));
  }

  /** 対象のプロダクトの評価基準の行（version・updated_at）を返す。 */
  private Map<String, Object> criteriaRowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT version, created_at, updated_at, status, remarks"
            + " FROM undecided_ag.evaluation_criteria WHERE product_id = ?",
        productId.value());
  }

  /** 対象のプロダクトの評価基準に属する評価項目の行を、表示順に返す。 */
  private List<Map<String, Object>> itemRowsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT i.category, i.name, i.weight, i.display_order"
            + " FROM undecided_ag.evaluation_criterion_items i"
            + " JOIN undecided_ag.evaluation_criteria c ON i.evaluation_criteria_id = c.id"
            + " WHERE c.product_id = ? ORDER BY i.display_order",
        productId.value());
  }

  private long countPublicationsInDb() {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject("SELECT COUNT(*) FROM event_publication", Long.class));
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    String json = result.getResponse().getContentAsString();
    Map<String, Object> problem = JsonPath.read(json, "$");
    assertThat(problem).containsKeys("title", "status", "detail");
    assertThat(problem).doesNotContainKeys("trace", "stackTrace", "exception");
    assertThat(json).doesNotContain("at undecided.").doesNotContain("java.lang.");
  }

  private static List<BigDecimal> weights(String json) {
    return JsonPath.<List<Number>>read(json, "$.items[*].weight").stream()
        .map(weight -> new BigDecimal(weight.toString()))
        .toList();
  }

  // ---- 正常系（基本フロー3、後置条件 INF-PR-01 の表示） ----

  @Test
  @DisplayName("定義した評価基準を参照したとき、200で定義APIの応答と同じID・プロダクトID・定義者・定義日時・備考・状態と、入力の順の評価項目を返す")
  void shouldReturnDefinedCriteria() throws Exception {
    // setUp と別のプロダクトに定義し、定義 API の応答と参照 API の応答を比べる
    SnowflakeId otherProductId = createProductWithTeam();
    MvcResult defined = define(otherProductId);
    String definedJson = defined.getResponse().getContentAsString();

    MvcResult result = get(otherProductId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id"))
        .isEqualTo(JsonPath.<Object>read(definedJson, "$.id"))
        .isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(json, "$.productId"))
        .isEqualTo(String.valueOf(otherProductId.value()));
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(String.valueOf(PO_ID.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEFINED");
    assertThat(JsonPath.<Object>read(json, "$.remarks")).isEqualTo(REMARKS);
    assertThat(JsonPath.<Object>read(json, "$.createdAt"))
        .isEqualTo(JsonPath.<Object>read(definedJson, "$.createdAt"));
    assertThat(JsonPath.<Object>read(json, "$.updatedAt"))
        .isEqualTo(JsonPath.<Object>read(definedJson, "$.updatedAt"));
    assertThat(JsonPath.<List<String>>read(json, "$.items[*].category"))
        .containsExactly("VALUE", "KANO", "RISK", "COST");
    assertThat(JsonPath.<List<String>>read(json, "$.items[*].name"))
        .containsExactly("顧客価値", "Kano分類", "技術リスク", "開発コスト");
    assertThat(weights(json))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("40"), new BigDecimal("20"), new BigDecimal("25"), new BigDecimal("15"));
  }

  @Test
  @DisplayName("評価基準を定義したプロダクトが複数あるとき、パスのプロダクトの評価基準だけを返す（別のプロダクトの評価基準を返さない）")
  void shouldReturnCriteriaOfRequestedProduct() throws Exception {
    SnowflakeId otherProductId = createProductWithTeam();
    String otherCriteriaId =
        JsonPath.read(define(otherProductId).getResponse().getContentAsString(), "$.id");

    MvcResult result = get(productId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.productId"))
        .isEqualTo(String.valueOf(productId.value()));
    assertThat(JsonPath.<Object>read(json, "$.id")).isNotEqualTo(otherCriteriaId);
  }

  @Test
  @DisplayName("評価基準を更新した後に参照したとき、200で更新後の評価項目（入力の順・新しい重み）と更新APIの応答と同じ更新日時を返す")
  void shouldReturnUpdatedCriteria() throws Exception {
    MvcResult updated = update();
    assertThat(updated.getResponse().getStatus()).isEqualTo(200);
    String updatedJson = updated.getResponse().getContentAsString();

    MvcResult result = get(productId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<String>>read(json, "$.items[*].category"))
        .containsExactly("COST", "VALUE", "RISK", "KANO");
    assertThat(weights(json))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("40"), new BigDecimal("30"), new BigDecimal("10"), new BigDecimal("20"));
    assertThat(JsonPath.<Object>read(json, "$.updatedAt"))
        .isEqualTo(JsonPath.<Object>read(updatedJson, "$.updatedAt"));
    assertThat(JsonPath.<Object>read(json, "$.id"))
        .isEqualTo(JsonPath.<Object>read(updatedJson, "$.id"));
  }

  // ---- 権限（ACT-01・ACT-02・ACT-05、制約1 全ユーザーが参照できる） ----

  @Test
  @DisplayName("スクラムチーム（PO）のないプロダクトの評価基準も、操作者を指定せずに200で参照できる（役割で判定しない、制約1）")
  void shouldReturnCriteriaWithoutProductOwner() throws Exception {
    SnowflakeId noTeamProductId = createProduct().getId();
    evaluationCriteriaRepository.saveAndFlush(
        EvaluationCriteria.define(
            SnowflakeId.of(nextId++),
            noTeamProductId,
            List.of(
                EvaluationCriterionItem.define(
                    SnowflakeId.of(nextId++),
                    EvaluationCategory.VALUE,
                    "顧客価値",
                    new BigDecimal("40")),
                EvaluationCriterionItem.define(
                    SnowflakeId.of(nextId++),
                    EvaluationCategory.KANO,
                    "Kano分類",
                    new BigDecimal("20")),
                EvaluationCriterionItem.define(
                    SnowflakeId.of(nextId++),
                    EvaluationCategory.RISK,
                    "技術リスク",
                    new BigDecimal("25")),
                EvaluationCriterionItem.define(
                    SnowflakeId.of(nextId++),
                    EvaluationCategory.COST,
                    "開発コスト",
                    new BigDecimal("15"))),
            null,
            PO_ID,
            LocalDateTime.of(2026, 12, 16, 10, 30)));

    MvcResult result = get(noTeamProductId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.productId"))
        .isEqualTo(String.valueOf(noTeamProductId.value()));
  }

  // ---- 参照で状態を変えない（UC 関連イベントなし） ----

  @Test
  @DisplayName("参照したとき、evaluation_criteriaのversion・更新日時と評価項目の行は変わらず、イベントも発行されずイベント発行ログも増えない")
  void shouldNotChangeStateOnView() throws Exception {
    Map<String, Object> rowBefore = criteriaRowInDb();
    List<Map<String, Object>> itemsBefore = itemRowsInDb();
    long publicationsBefore = countPublicationsInDb();

    MvcResult first = get(productId);
    MvcResult second = get(productId);

    assertThat(first.getResponse().getStatus()).isEqualTo(200);
    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    assertThat(criteriaRowInDb()).isEqualTo(rowBefore);
    assertThat(itemRowsInDb()).isEqualTo(itemsBefore);
    assertThat(RECORDED_EVENTS).isEmpty();
    assertThat(countPublicationsInDb()).isEqualTo(publicationsBefore);
  }

  // ---- 代替フロー3a（評価基準が未定義）と入力エラー ----

  @Test
  @DisplayName("プロダクトに評価基準が定義されていないとき、404（RFC 9457）となり、detailは「Evaluation criteria not found: product {id}」（代替フロー3a）")
  void shouldReturnNotFoundForUndefinedCriteria() throws Exception {
    SnowflakeId undefinedProductId = createProductWithTeam();

    MvcResult result = get(undefinedProductId);

    assertProblem(result, 404);
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Evaluation criteria not found: product " + undefinedProductId.value());
  }

  @Test
  @DisplayName("存在しないプロダクトを参照したとき、404（RFC 9457）となる（評価基準がない）")
  void shouldReturnNotFoundForMissingProduct() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    assertProblem(get(missingId), 404);
  }

  @Test
  @DisplayName("プロダクトIDが数値でないとき、400（RFC 9457）となる")
  void shouldRejectNonNumericProductId() throws Exception {
    assertProblem(get("abc"), 400);
  }
}
