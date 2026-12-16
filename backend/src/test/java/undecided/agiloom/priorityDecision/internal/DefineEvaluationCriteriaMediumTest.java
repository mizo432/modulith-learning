package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import org.springframework.dao.DataIntegrityViolationException;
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
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaDefined;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準の定義（UC-PR-001）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam を用意し、コマンド API（POST）から権限の検証ポートの実装（productDiscovery 側の
 * PriorityDecisionRoleCheckImpl）、プロダクトごとに評価基準が未定義であること、evaluation_criteria・evaluation_criterion_items の
 * 行の登録、EVT-PR-001（{@link EvaluationCriteriaDefined}）の受信までを通して確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  DefineEvaluationCriteriaMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("評価基準の定義の統合テスト（UC-PR-001）")
class DefineEvaluationCriteriaMediumTest {

  static final List<EvaluationCriteriaDefined> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    EvaluationCriteriaDefinedRecorder evaluationCriteriaDefinedRecorder() {
      return new EvaluationCriteriaDefinedRecorder();
    }
  }

  static class EvaluationCriteriaDefinedRecorder {
    @EventListener
    void on(EvaluationCriteriaDefined event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_160_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_160_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_160_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_160_999L);
  private static final LocalDateTime PRODUCT_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final String REMARKS = "四半期ごとに見直す";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private EvaluationCriteriaRepository evaluationCriteriaRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_600_000L;

  private SnowflakeId productId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    productId = createProductWithTeam(null);
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。deletedAt を渡すと論理削除済みにする。 */
  private SnowflakeId createProductWithTeam(@Nullable LocalDateTime deletedAt) {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PR評価基準統合テスト用プロダクト")
                .description("UC-PR-001")
                .status(ProductStatus.ACTIVE)
                .createdAt(PRODUCT_CREATED_AT)
                .updatedAt(PRODUCT_CREATED_AT)
                .deletedAt(deletedAt)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("PR評価基準統合テスト用チーム")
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

  private static String body(SnowflakeId actorId, String... items) {
    return "{\"actorEmployeeId\":\"%d\",\"remarks\":\"%s\",\"items\":[%s]}"
        .formatted(actorId.value(), REMARKS, String.join(",", items));
  }

  /** 4 カテゴリを 1 項目ずつ含み、重みの合計が 100 の本文（40 + 20 + 25 + 15）。 */
  private static String validBody(SnowflakeId actorId) {
    return body(
        actorId,
        item("VALUE", "顧客価値", "40"),
        item("KANO", "Kano分類", "20"),
        item("RISK", "技術リスク", "25"),
        item("COST", "開発コスト", "15"));
  }

  private MvcResult post(String targetProductId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/products/" + targetProductId + "/evaluation-criteria")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(SnowflakeId targetProductId, String body) throws Exception {
    return post(String.valueOf(targetProductId.value()), body);
  }

  private MvcResult post(String body) throws Exception {
    return post(productId, body);
  }

  /**
   * 対象のプロダクトの評価基準の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * プロダクト ID で行を特定する。
   */
  private Map<String, Object> criteriaRowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT product_id, status, remarks, created_by, version, created_at, updated_at"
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

  private long countCriteriaInDb(SnowflakeId targetProductId) {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.evaluation_criteria WHERE product_id = ?",
            Long.class,
            targetProductId.value()));
  }

  private long countCriteriaInDb() {
    return countCriteriaInDb(productId);
  }

  private long countAllItemsInDb() {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.evaluation_criterion_items", Long.class));
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static LocalDateTime dateTime(Map<String, Object> row, String column) {
    return ((Timestamp) Objects.requireNonNull(row.get(column))).toLocalDateTime();
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> problem = JsonPath.read(result.getResponse().getContentAsString(), "$");
    assertThat(problem).containsKeys("title", "status", "detail");
    assertThat(problem).doesNotContainKeys("trace", "stackTrace", "exception");
  }

  private void assertNothingStored(MvcResult result, int status) throws Exception {
    assertProblem(result, status);
    assertThat(countCriteriaInDb()).isZero();
    assertThat(countAllItemsInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー3〜6、後置条件） ----

  @Test
  @DisplayName("POが定義したとき、201で定義済みの評価基準を返し、evaluation_criteriaに定義済み・備考・定義者PO・version 0の行が1件登録される")
  void shouldDefineCriteriaRowByProductOwner() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.productId"))
        .isEqualTo(String.valueOf(productId.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEFINED");
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(String.valueOf(PO_ID.value()));

    assertThat(countCriteriaInDb()).isEqualTo(1);
    Map<String, Object> row = criteriaRowInDb();
    assertThat(row.get("status")).isEqualTo("DEFINED");
    assertThat(row.get("remarks")).isEqualTo(REMARKS);
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
  }

  @Test
  @DisplayName("定義したとき、evaluation_criterion_itemsに評価項目のカテゴリ（コード値）・項目名・重みが入力の順に登録され、応答も同じ順で返る")
  void shouldStoreItemsInInputOrder() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    List<Map<String, Object>> items = itemRowsInDb();
    assertThat(items)
        .extracting(row -> row.get("category"), row -> row.get("name"))
        .containsExactly(
            tuple("VALUE", "顧客価値"),
            tuple("KANO", "Kano分類"),
            tuple("RISK", "技術リスク"),
            tuple("COST", "開発コスト"));
    assertThat(items)
        .extracting(row -> (BigDecimal) row.get("weight"))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("40"), new BigDecimal("20"), new BigDecimal("25"), new BigDecimal("15"));
    assertThat(
            JsonPath.<List<String>>read(
                result.getResponse().getContentAsString(), "$.items[*].category"))
        .containsExactly("VALUE", "KANO", "RISK", "COST");
  }

  @Test
  @DisplayName("定義したとき、EvaluationCriteriaDefined（EVT-PR-001）が1回発行され、応答の評価基準ID・プロダクトID・定義者PO・保存した定義日時を持つ（後置条件）")
  void shouldPublishDefinedOnce() throws Exception {
    MvcResult result = post(validBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    EvaluationCriteriaDefined event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.criteriaId().value())).isEqualTo(responseId);
    assertThat(event.productId()).isEqualTo(productId);
    assertThat(event.definedBy()).isEqualTo(PO_ID);
    // DB の timestamp はマイクロ秒精度のため、保存した定義日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.definedAt())
        .isCloseTo(dateTime(criteriaRowInDb(), "created_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("別のプロダクトであれば、それぞれ201で評価基準を定義できる（未定義の判定はプロダクトごと）")
  void shouldAllowDefinitionForAnotherProduct() throws Exception {
    SnowflakeId anotherProductId = createProductWithTeam(null);
    post(validBody(PO_ID));

    MvcResult second = post(anotherProductId, validBody(PO_ID));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(countCriteriaInDb()).isEqualTo(1);
    assertThat(countCriteriaInDb(anotherProductId)).isEqualTo(1);
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  // ---- 入力エラー（代替フロー3a・制約1・制約2、BR-PR-01、INF-PR-02） ----

  @Test
  @DisplayName("必須カテゴリ（コスト）の評価項目がないとき、重みの合計が100でも400となり行は登録されずイベントも発行されない（代替フロー3a・制約1）")
  void shouldRejectMissingCategory() throws Exception {
    MvcResult result =
        post(
            body(
                PO_ID,
                item("VALUE", "顧客価値", "40"),
                item("KANO", "Kano分類", "30"),
                item("RISK", "技術リスク", "30")));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("重みの合計が99.99のとき、400となり行は登録されずイベントも発行されない（制約2）")
  void shouldRejectWrongTotal() throws Exception {
    MvcResult result =
        post(
            body(
                PO_ID,
                item("VALUE", "顧客価値", "40"),
                item("KANO", "Kano分類", "20"),
                item("RISK", "技術リスク", "25"),
                item("COST", "開発コスト", "14.99")));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("同じカテゴリに同じ項目名の評価項目が2つあるとき、400となり行は登録されずイベントも発行されない（INF-PR-02 単一性）")
  void shouldRejectDuplicateCategoryAndName() throws Exception {
    MvcResult result =
        post(
            body(
                PO_ID,
                item("VALUE", "顧客価値", "20"),
                item("VALUE", "顧客価値", "20"),
                item("KANO", "Kano分類", "20"),
                item("RISK", "技術リスク", "25"),
                item("COST", "開発コスト", "15")));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("項目名が空白だけのとき、400となり行は登録されずイベントも発行されない（BR-PR-01）")
  void shouldRejectBlankItemName() throws Exception {
    MvcResult result =
        post(
            body(
                PO_ID,
                item("VALUE", "   ", "40"),
                item("KANO", "Kano分類", "20"),
                item("RISK", "技術リスク", "25"),
                item("COST", "開発コスト", "15")));

    assertNothingStored(result, 400);
  }

  @Test
  @DisplayName("プロダクトIDが数値でないとき、400となる")
  void shouldRejectNonNumericProductId() throws Exception {
    MvcResult result = post("abc", validBody(PO_ID));

    assertProblem(result, 400);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("本文がJSONとして読めないとき、400となる")
  void shouldRejectMalformedBody() throws Exception {
    assertNothingStored(post("{\"items\":"), 400);
  }

  // ---- 権限（PO のみ、ACT-02） ----

  @Test
  @DisplayName("開発者が定義したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectDeveloper() throws Exception {
    assertNothingStored(post(validBody(DEVELOPER_ID)), 403);
  }

  @Test
  @DisplayName("SMが定義したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectScrumMaster() throws Exception {
    assertNothingStored(post(validBody(SM_ID)), 403);
  }

  @Test
  @DisplayName("チーム外の従業員が定義したとき、403となり行は登録されずイベントも発行されない")
  void shouldRejectOutsider() throws Exception {
    assertNothingStored(post(validBody(OUTSIDER_ID)), 403);
  }

  @Test
  @DisplayName("存在しないプロダクトに定義したとき、403となり行は登録されずイベントも発行されない（POであることを確認できない）")
  void shouldRejectMissingProduct() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = post(missingId, validBody(PO_ID));

    assertProblem(result, 403);
    assertThat(countCriteriaInDb(missingId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("論理削除済みのプロダクトに、そのチームのPOが定義したとき、403となり行は登録されない")
  void shouldRejectDeletedProduct() throws Exception {
    SnowflakeId deletedProductId = createProductWithTeam(PRODUCT_CREATED_AT);

    MvcResult result = post(deletedProductId, validBody(PO_ID));

    assertProblem(result, 403);
    assertThat(countCriteriaInDb(deletedProductId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（評価基準が未定義であること） ----

  @Test
  @DisplayName("同じプロダクトに2回目の定義をしたとき、409となり、評価基準は1件・評価項目は最初の内容のまま残り、イベントは最初の1回だけ")
  void shouldRejectSecondDefinitionForSameProduct() throws Exception {
    post(validBody(PO_ID));

    MvcResult second =
        post(
            body(
                PO_ID,
                item("VALUE", "事業価値", "25"),
                item("KANO", "Kano分類", "25"),
                item("RISK", "技術リスク", "25"),
                item("COST", "開発コスト", "25")));

    assertProblem(second, 409);
    assertThat(countCriteriaInDb()).isEqualTo(1);
    assertThat(itemRowsInDb())
        .extracting(row -> row.get("name"))
        .containsExactly("顧客価値", "Kano分類", "技術リスク", "開発コスト");
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("事前の定義済みの確認をすり抜けて同じプロダクトの2件目を保存しようとしても、一意制約で拒否される（同時の定義への備え）")
  void shouldRejectSecondRowByUniqueConstraint() {
    evaluationCriteriaRepository.saveAndFlush(criteria(productId));

    assertThatThrownBy(() -> evaluationCriteriaRepository.saveAndFlush(criteria(productId)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private EvaluationCriteria criteria(SnowflakeId targetProductId) {
    return EvaluationCriteria.define(
        SnowflakeId.of(nextId++),
        targetProductId,
        List.of(
            EvaluationCriterionItem.define(
                SnowflakeId.of(nextId++), EvaluationCategory.VALUE, "顧客価値", new BigDecimal("40")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(nextId++), EvaluationCategory.KANO, "Kano分類", new BigDecimal("20")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(nextId++), EvaluationCategory.RISK, "技術リスク", new BigDecimal("25")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(nextId++), EvaluationCategory.COST, "開発コスト", new BigDecimal("15"))),
        null,
        PO_ID,
        PRODUCT_CREATED_AT);
  }
}
