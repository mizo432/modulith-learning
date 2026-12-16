package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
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
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaUpdated;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準の更新（UC-PR-002 評価基準を更新する）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam を用意し、定義 API（POST、UC-PR-001）で評価基準を定義した後、更新 API（PUT）から権限の検証ポートの
 * 実装（productDiscovery 側の PriorityDecisionRoleCheckImpl）、評価基準があること、evaluation_criteria・evaluation_criterion_items の
 * 行の更新（version による楽観ロック、カテゴリと項目名の組の一意制約）、EVT-PR-002（{@link EvaluationCriteriaUpdated}）の受信までを
 * 通して確かめる。テストの準備のためだけに他モジュールのリポジトリを使う（DefineEvaluationCriteriaMediumTest と同じ方法）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  UpdateEvaluationCriteriaMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("評価基準の更新の統合テスト（UC-PR-002）")
class UpdateEvaluationCriteriaMediumTest {

  static final List<EvaluationCriteriaUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    EvaluationCriteriaUpdatedRecorder evaluationCriteriaUpdatedRecorder() {
      return new EvaluationCriteriaUpdatedRecorder();
    }
  }

  static class EvaluationCriteriaUpdatedRecorder {
    @EventListener
    void on(EvaluationCriteriaUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_170_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_170_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_170_003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_170_999L);
  private static final LocalDateTime PRODUCT_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final String REMARKS = "四半期ごとに見直す";
  private static final String REASON = "リスクの比重を下げ、コストを重視する";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_700_000L;

  private SnowflakeId productId;

  @BeforeEach
  void setUp() throws Exception {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    productId = createProductWithTeam();
    MvcResult defined = define(productId);
    assertThat(defined.getResponse().getStatus()).isEqualTo(201);
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチームを持つプロダクトを作る。 */
  private SnowflakeId createProductWithTeam() {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PR評価基準更新統合テスト用プロダクト")
                .description("UC-PR-002")
                .status(ProductStatus.ACTIVE)
                .createdAt(PRODUCT_CREATED_AT)
                .updatedAt(PRODUCT_CREATED_AT)
                .build());
    scrumTeamRepository.save(
        ScrumTeam.builder()
            .id(SnowflakeId.of(nextId++))
            .name("PR評価基準更新統合テスト用チーム")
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

  private static String updateBody(SnowflakeId actorId, String reason, String... items) {
    return "{\"actorEmployeeId\":\"%d\",\"reason\":\"%s\",\"items\":[%s]}"
        .formatted(actorId.value(), reason, String.join(",", items));
  }

  /** 定義済みと同じカテゴリと項目名の組のまま、重みだけを変えた本文（30 + 20 + 10 + 40）。 */
  private static String weightOnlyBody(SnowflakeId actorId) {
    return updateBody(
        actorId,
        REASON,
        item("VALUE", "顧客価値", "30"),
        item("KANO", "Kano分類", "20"),
        item("RISK", "技術リスク", "10"),
        item("COST", "開発コスト", "40"));
  }

  private MvcResult send(
      MockHttpServletRequestBuilder request, String body) throws Exception {
    MvcResult result =
        mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    // JdbcTemplate は Hibernate の未反映の変更を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult put(String targetProductId, String body) throws Exception {
    return send(
        MockMvcRequestBuilders.put("/api/v1/products/" + targetProductId + "/evaluation-criteria"),
        body);
  }

  private MvcResult put(String body) throws Exception {
    return put(String.valueOf(productId.value()), body);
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

  /**
   * イベント発行ログ（Spring Modulith の event_publication）に保存された EVT-PR-002 の本文（シリアライズしたイベント）を、保存した順に
   * 返す。変更理由・日時の記録（UC-PR-002 制約2）は、専用の監査ログではなくこの発行ログで担保する（AGENTS.md、issue-1017-plan.md D6）。
   */
  private List<String> changeHistoryInPublicationLog() {
    return jdbcTemplate.queryForList(
        "SELECT serialized_event FROM event_publication WHERE event_type = ?"
            + " ORDER BY publication_date",
        String.class,
        EvaluationCriteriaUpdated.class.getName());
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

  /** 行が定義したときのまま（評価項目 40・20・25・15、version 0、更新日時は定義日時）で、イベントが発行されていないことを確かめる。 */
  private void assertUnchanged(MvcResult result, int status) throws Exception {
    assertProblem(result, status);
    Map<String, Object> row = criteriaRowInDb();
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
    List<Map<String, Object>> items = itemRowsInDb();
    assertThat(items)
        .extracting(r -> r.get("category"), r -> r.get("name"))
        .containsExactly(
            tuple("VALUE", "顧客価値"),
            tuple("KANO", "Kano分類"),
            tuple("RISK", "技術リスク"),
            tuple("COST", "開発コスト"));
    assertThat(items)
        .extracting(r -> (BigDecimal) r.get("weight"))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("40"), new BigDecimal("20"), new BigDecimal("25"), new BigDecimal("15"));
    assertThat(RECORDED_EVENTS).isEmpty();
    assertThat(changeHistoryInPublicationLog()).isEmpty();
  }

  // ---- 正常系（基本フロー3・5、制約2、後置条件） ----

  @Test
  @DisplayName("POが組を変えずに重みだけを更新したとき、200を返し、evaluation_criterion_itemsの重みが新しい値になる（一意制約に違反しない）")
  void shouldUpdateWeightsOfSamePairs() throws Exception {
    MvcResult result = put(weightOnlyBody(PO_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> items = itemRowsInDb();
    assertThat(items)
        .extracting(r -> r.get("category"), r -> r.get("name"), r -> number(r, "display_order"))
        .containsExactly(
            tuple("VALUE", "顧客価値", 0L),
            tuple("KANO", "Kano分類", 1L),
            tuple("RISK", "技術リスク", 2L),
            tuple("COST", "開発コスト", 3L));
    assertThat(items)
        .extracting(r -> (BigDecimal) r.get("weight"))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("10"), new BigDecimal("40"));
    assertThat(
            JsonPath.<List<Number>>read(
                result.getResponse().getContentAsString(), "$.items[*].weight"))
        .extracting(weight -> new BigDecimal(weight.toString()))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("10"), new BigDecimal("40"));
  }

  @Test
  @DisplayName("評価項目を追加・削除・並べ替えたとき、evaluation_criterion_itemsは入力の項目だけが入力の順（display_order 0始まり）で残り、応答も同じ順になる")
  void shouldReplaceItemRows() throws Exception {
    MvcResult result =
        put(
            updateBody(
                PO_ID,
                REASON,
                item("COST", "開発コスト", "20"),
                item("VALUE", "事業価値", "10"),
                item("RISK", "技術リスク", "30"),
                item("KANO", "顧客満足", "10"),
                item("VALUE", "顧客価値", "30")));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> items = itemRowsInDb();
    assertThat(items)
        .extracting(r -> r.get("category"), r -> r.get("name"), r -> number(r, "display_order"))
        .containsExactly(
            tuple("COST", "開発コスト", 0L),
            tuple("VALUE", "事業価値", 1L),
            tuple("RISK", "技術リスク", 2L),
            tuple("KANO", "顧客満足", 3L),
            tuple("VALUE", "顧客価値", 4L));
    assertThat(items)
        .extracting(r -> (BigDecimal) r.get("weight"))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("20"),
            new BigDecimal("10"),
            new BigDecimal("30"),
            new BigDecimal("10"),
            new BigDecimal("30"));
    assertThat(
            JsonPath.<List<String>>read(result.getResponse().getContentAsString(), "$.items[*].name"))
        .containsExactly("開発コスト", "事業価値", "技術リスク", "顧客満足", "顧客価値");
  }

  @Test
  @DisplayName("更新したとき、evaluation_criteriaの同じ行がversion 1・更新日時が定義日時以降になり、状態・備考・定義者・定義日時は変わらない（備考は本文に含めても更新しない）")
  void shouldUpdateCriteriaRowKeepingDefinition() throws Exception {
    Map<String, Object> before = criteriaRowInDb();
    String bodyWithRemarks =
        weightOnlyBody(PO_ID).replaceFirst("\\{", "{\"remarks\":\"別の備考\",");

    MvcResult result = put(bodyWithRemarks);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(countCriteriaInDb(productId)).isEqualTo(1);
    Map<String, Object> row = criteriaRowInDb();
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "updated_at")).isAfterOrEqualTo(dateTime(before, "created_at"));
    assertThat(row.get("status")).isEqualTo("DEFINED");
    assertThat(row.get("remarks")).isEqualTo(REMARKS);
    assertThat(number(row, "created_by")).isEqualTo(PO_ID.value());
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(before, "created_at"));
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.remarks"))
        .isEqualTo(REMARKS);
  }

  @Test
  @DisplayName("更新したとき、EvaluationCriteriaUpdated（EVT-PR-002）が1回発行され、応答の評価基準ID・プロダクトID・更新者PO・保存した更新日時・変更理由を持つ（後置条件、制約2）")
  void shouldPublishUpdatedOnce() throws Exception {
    MvcResult result = put(weightOnlyBody(PO_ID));

    assertThat(RECORDED_EVENTS).hasSize(1);
    EvaluationCriteriaUpdated event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.criteriaId().value())).isEqualTo(responseId);
    assertThat(event.productId()).isEqualTo(productId);
    assertThat(event.updatedBy()).isEqualTo(PO_ID);
    assertThat(event.reason()).isEqualTo(REASON);
    // DB の timestamp はマイクロ秒精度のため、保存した更新日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.updatedAt())
        .isCloseTo(dateTime(criteriaRowInDb(), "updated_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("続けて2回更新したとき、行は2回目の評価項目になり、versionは2、イベントは2回発行される")
  void shouldUpdateTwice() throws Exception {
    put(weightOnlyBody(PO_ID));

    MvcResult second =
        put(
            updateBody(
                PO_ID,
                "再見直し",
                item("VALUE", "顧客価値", "25"),
                item("KANO", "Kano分類", "25"),
                item("RISK", "技術リスク", "25"),
                item("COST", "開発コスト", "25")));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    assertThat(number(criteriaRowInDb(), "version")).isEqualTo(2);
    assertThat(itemRowsInDb())
        .extracting(r -> (BigDecimal) r.get("weight"))
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("25"), new BigDecimal("25"), new BigDecimal("25"), new BigDecimal("25"));
    assertThat(RECORDED_EVENTS)
        .extracting(EvaluationCriteriaUpdated::reason)
        .containsExactly(REASON, "再見直し");
  }

  // ---- 変更履歴の記録（UC-PR-002 制約2、イベント発行ログ） ----

  @Test
  @DisplayName("更新したとき、変更理由と更新日時を持つEVT-PR-002がイベント発行ログ（event_publication）に1件保存される（UC 制約2 変更理由・日時の記録）")
  void shouldRecordChangeHistoryInPublicationLog() throws Exception {
    put(weightOnlyBody(PO_ID));

    List<String> history = changeHistoryInPublicationLog();
    assertThat(history).hasSize(1);
    assertThat(history.get(0))
        .contains(REASON)
        .contains("\"updatedAt\"")
        .contains(String.valueOf(productId.value()));
  }

  @Test
  @DisplayName("2回更新したとき、イベント発行ログにそれぞれの変更理由を持つEVT-PR-002が2件残る（更新ごとに変更履歴が残る）")
  void shouldRecordEachUpdateInPublicationLog() throws Exception {
    put(weightOnlyBody(PO_ID));
    put(
        updateBody(
            PO_ID,
            "再見直し",
            item("VALUE", "顧客価値", "25"),
            item("KANO", "Kano分類", "25"),
            item("RISK", "技術リスク", "25"),
            item("COST", "開発コスト", "25")));

    List<String> history = changeHistoryInPublicationLog();
    assertThat(history).hasSize(2);
    assertThat(history.get(0)).contains(REASON);
    assertThat(history.get(1)).contains("再見直し");
  }

  // ---- 入力エラー（代替フロー3a・制約1・制約2、BUC-PR-01 制約3、INF-PR-02） ----

  @Test
  @DisplayName("重みの合計が100.01のとき、400となり行は更新されずイベントも発行されない（代替フロー3a・制約1）")
  void shouldRejectWrongTotal() throws Exception {
    MvcResult result =
        put(
            updateBody(
                PO_ID,
                REASON,
                item("VALUE", "顧客価値", "30"),
                item("KANO", "Kano分類", "20"),
                item("RISK", "技術リスク", "10"),
                item("COST", "開発コスト", "40.01")));

    assertUnchanged(result, 400);
  }

  @Test
  @DisplayName("必須カテゴリ（コスト）の評価項目がないとき、重みの合計が100でも400となり行は更新されずイベントも発行されない（BUC-PR-01 制約3）")
  void shouldRejectMissingCategory() throws Exception {
    MvcResult result =
        put(
            updateBody(
                PO_ID,
                REASON,
                item("VALUE", "顧客価値", "40"),
                item("KANO", "Kano分類", "30"),
                item("RISK", "技術リスク", "30")));

    assertUnchanged(result, 400);
  }

  @Test
  @DisplayName("同じカテゴリに同じ項目名の評価項目が2つあるとき、400となり行は更新されずイベントも発行されない（INF-PR-02 単一性）")
  void shouldRejectDuplicateCategoryAndName() throws Exception {
    MvcResult result =
        put(
            updateBody(
                PO_ID,
                REASON,
                item("VALUE", "顧客価値", "20"),
                item("VALUE", "顧客価値", "20"),
                item("KANO", "Kano分類", "20"),
                item("RISK", "技術リスク", "25"),
                item("COST", "開発コスト", "15")));

    assertUnchanged(result, 400);
  }

  @Test
  @DisplayName("変更理由が空白だけのとき、400となり行は更新されずイベントも発行されない（UC 制約2）")
  void shouldRejectBlankReason() throws Exception {
    MvcResult result =
        put(
            updateBody(
                PO_ID,
                "  ",
                item("VALUE", "顧客価値", "30"),
                item("KANO", "Kano分類", "20"),
                item("RISK", "技術リスク", "10"),
                item("COST", "開発コスト", "40")));

    assertUnchanged(result, 400);
  }

  @Test
  @DisplayName("プロダクトIDが数値でないとき、400となり行は更新されない")
  void shouldRejectNonNumericProductId() throws Exception {
    assertUnchanged(put("abc", weightOnlyBody(PO_ID)), 400);
  }

  // ---- 権限（PO のみ、ACT-02） ----

  @Test
  @DisplayName("開発者・SM・チーム外の従業員が更新したとき、403となり行は更新されずイベントも発行されない")
  void shouldRejectNonProductOwners() throws Exception {
    for (SnowflakeId actor : List.of(DEVELOPER_ID, SM_ID, OUTSIDER_ID)) {
      assertUnchanged(put(weightOnlyBody(actor)), 403);
    }
  }

  @Test
  @DisplayName("存在しないプロダクトを更新したとき、403となり行は作られずイベントも発行されない（POであることを確認できない）")
  void shouldRejectMissingProduct() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = put(String.valueOf(missingId.value()), weightOnlyBody(PO_ID));

    assertProblem(result, 403);
    assertThat(countCriteriaInDb(missingId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（評価基準が定義済みであること） ----

  @Test
  @DisplayName("POだがプロダクトに評価基準が定義されていないとき、404となり評価基準は作られずイベントも発行されない（前置条件）")
  void shouldRejectUndefinedCriteria() throws Exception {
    SnowflakeId undefinedProductId = createProductWithTeam();

    MvcResult result = put(String.valueOf(undefinedProductId.value()), weightOnlyBody(PO_ID));

    assertProblem(result, 404);
    assertThat(countCriteriaInDb(undefinedProductId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
    assertThat(changeHistoryInPublicationLog()).isEmpty();
  }
}
