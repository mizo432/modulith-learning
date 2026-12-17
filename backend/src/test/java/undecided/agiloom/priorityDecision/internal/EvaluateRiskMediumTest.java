package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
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
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskEvaluated;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リスク評価（UC-PR-006 リスクを評価する）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam・BacklogItem を用意し、リスク評価 API（PUT）から、要求項目の照会ポートの実装（requirementBacklog 側の
 * PriorityDecisionBacklogItemQueryImpl）、チーム単位の PO または開発者の判定ポートの実装（productDiscovery 側の
 * PriorityDecisionRoleCheckImpl）、risk_assessments の行の登録・更新、EVT-PR-005（{@link RiskEvaluated}）の受信までを通して確かめる。
 * テストの準備のためだけに他モジュールのリポジトリとエンティティを使う（ClassifyKanoCategoryMediumTest と同じ方法。BacklogItem の
 * リポジトリはパッケージプライベートのため EntityManager で保存する）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, EvaluateRiskMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("リスク評価の統合テスト（UC-PR-006）")
class EvaluateRiskMediumTest {

  static final List<RiskEvaluated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    RiskEvaluatedRecorder riskEvaluatedRecorder() {
      return new RiskEvaluatedRecorder();
    }
  }

  static class RiskEvaluatedRecorder {
    @EventListener
    void on(RiskEvaluated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_300_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_300_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_300_003L);
  private static final SnowflakeId OTHER_TEAM_PO_ID = SnowflakeId.of(1_300_004L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_300_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 3_000_000L;

  /** PO_ID が PO、DEVELOPER_ID が開発者のチームに属する要求項目。 */
  private SnowflakeId backlogItemId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    SnowflakeId teamId = createTeam(PO_ID, null);
    createTeam(OTHER_TEAM_PO_ID, null);
    backlogItemId = createBacklogItem(teamId);
  }

  /** プロダクトとチーム（PO・SM・開発者がそろう）を作り、チームの ID を返す。deletedAt を指定するとプロダクトを論理削除済みにする。 */
  private SnowflakeId createTeam(SnowflakeId poId, @Nullable LocalDateTime deletedAt) {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PRリスク評価統合テスト用プロダクト")
                .description("UC-PR-006")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .deletedAt(deletedAt)
                .build());
    ScrumTeam team =
        scrumTeamRepository.save(
            ScrumTeam.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PRリスク評価統合テスト用チーム")
                .businessDomain("テスト領域")
                .poEmployeeId(poId)
                .poName("PO")
                .smEmployeeId(SM_ID)
                .smName("SM")
                .memberEmployeeIds(List.of(poId, SM_ID, DEVELOPER_ID))
                .product(product)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build());
    return team.getId();
  }

  /** チームに属する要求項目（バックログアイテム）を作る。 */
  private SnowflakeId createBacklogItem(SnowflakeId teamId) {
    BacklogItem item =
        BacklogItem.builder()
            .id(SnowflakeId.of(nextId++))
            .title("リスクを評価する要求項目")
            .creatorName("PO")
            .creatorEmployeeId(PO_ID)
            .scrumTeamId(teamId)
            .value(50)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build();
    entityManager.persist(item);
    entityManager.flush();
    return item.getId();
  }

  /** 本文を作る。probability・impact が null なら本文に含めない。 */
  private static String body(
      SnowflakeId actorId,
      String riskLevelToken,
      @Nullable String probability,
      @Nullable String impact) {
    StringBuilder body =
        new StringBuilder(
            "{\"actorEmployeeId\":\"%d\",\"riskLevel\":%s"
                .formatted(actorId.value(), riskLevelToken));
    if (probability != null) {
      body.append(",\"probability\":").append(probability);
    }
    if (impact != null) {
      body.append(",\"impact\":").append(impact);
    }
    return body.append("}").toString();
  }

  private static String body(SnowflakeId actorId, RiskLevel level) {
    return body(actorId, "\"" + level.name() + "\"", "0.3", "7.5");
  }

  private MvcResult put(String targetBacklogItemId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/backlog-items/" + targetBacklogItemId + "/risk-assessment")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の変更を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult put(String body) throws Exception {
    return put(String.valueOf(backlogItemId.value()), body);
  }

  private MvcResult putValueScore(int valueScore) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/backlog-items/" + backlogItemId.value() + "/value-score")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"actorEmployeeId\":\"%d\",\"valueScore\":%d}"
                            .formatted(PO_ID.value(), valueScore)))
            .andReturn();
    entityManager.flush();
    return result;
  }

  /**
   * 要求項目のリスク評価結果の行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく要求項目 ID で
   * 行を特定する（ClassifyKanoCategoryMediumTest と同じ方法）。
   */
  private List<Map<String, Object>> assessmentRowsInDb(SnowflakeId targetBacklogItemId) {
    return jdbcTemplate.queryForList(
        "SELECT risk_level, probability, impact, evaluated_by, evaluated_at, version, created_at,"
            + " updated_at FROM undecided_ag.risk_assessments WHERE backlog_item_id = ?",
        targetBacklogItemId.value());
  }

  private Map<String, Object> singleAssessmentRowInDb() {
    List<Map<String, Object>> rows = assessmentRowsInDb(backlogItemId);
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private List<Map<String, Object>> scoreRowsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT value_score, evaluated_by, evaluated_at, version"
            + " FROM undecided_ag.priority_scores WHERE backlog_item_id = ?",
        backlogItemId.value());
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static BigDecimal decimal(Map<String, Object> row, String column) {
    return new BigDecimal(Objects.requireNonNull(row.get(column)).toString());
  }

  private static LocalDateTime dateTime(Map<String, Object> row, String column) {
    return ((Timestamp) Objects.requireNonNull(row.get(column))).toLocalDateTime();
  }

  private static String json(MvcResult result) throws Exception {
    return result.getResponse().getContentAsString();
  }

  private static BigDecimal decimalAt(String json, String path) {
    Number value = JsonPath.read(json, path);
    return new BigDecimal(value.toString());
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> problem = JsonPath.read(json(result), "$");
    assertThat(problem).containsKeys("title", "status", "detail");
    assertThat(problem).doesNotContainKeys("trace", "stackTrace", "exception");
  }

  /** エラー応答で、対象の要求項目の評価結果の行が作られず、イベントも発行されていないことを確かめる。 */
  private void assertNotEvaluated(MvcResult result, int status) throws Exception {
    assertProblem(result, status);
    assertThat(assessmentRowsInDb(backlogItemId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー2〜7、後置条件、BUC-PR-02 制約2） ----

  @Test
  @DisplayName("所属チームのPOが評価結果のない要求項目を評価したとき、200を返し、risk_assessmentsにリスクレベル・発生確率・影響度・評価者・評価日時の行が1つでき、version 0になる")
  void shouldRegisterAssessment() throws Exception {
    MvcResult result = put(body(PO_ID, RiskLevel.HIGH));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleAssessmentRowInDb();
    assertThat(row.get("risk_level")).isEqualTo("HIGH");
    assertThat(decimal(row, "probability")).isEqualByComparingTo("0.30");
    assertThat(decimal(row, "impact")).isEqualByComparingTo("7.50");
    assertThat(number(row, "evaluated_by")).isEqualTo(PO_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(row, "evaluated_at"));
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "evaluated_at"));
    String response = json(result);
    assertThat(JsonPath.<Object>read(response, "$.backlogItemId"))
        .isEqualTo(String.valueOf(backlogItemId.value()));
    assertThat(JsonPath.<Object>read(response, "$.id")).isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(response, "$.riskLevel")).isEqualTo("HIGH");
    assertThat(decimalAt(response, "$.probability")).isEqualByComparingTo("0.30");
    assertThat(decimalAt(response, "$.impact")).isEqualByComparingTo("7.50");
    assertThat(JsonPath.<Object>read(response, "$.evaluatedBy"))
        .isEqualTo(String.valueOf(PO_ID.value()));
  }

  @Test
  @DisplayName("所属チームの開発者が評価したとき、200を返し、評価者が開発者の行が1つできる（ACT-04、BUC-PR-02 アクティビティ3）")
  void shouldAllowDeveloper() throws Exception {
    MvcResult result = put(body(DEVELOPER_ID, RiskLevel.MEDIUM));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleAssessmentRowInDb();
    assertThat(row.get("risk_level")).isEqualTo("MEDIUM");
    assertThat(number(row, "evaluated_by")).isEqualTo(DEVELOPER_ID.value());
    assertThat(RECORDED_EVENTS).extracting(RiskEvaluated::evaluatedBy).containsExactly(DEVELOPER_ID);
  }

  @Test
  @DisplayName("発生確率・影響度を省略して評価したとき、200を返し、行の発生確率・影響度はNULLになる（必須はリスクレベルだけ、M3）")
  void shouldRegisterWithoutProbabilityAndImpact() throws Exception {
    MvcResult result = put(body(PO_ID, "\"LOW\"", null, null));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleAssessmentRowInDb();
    assertThat(row.get("risk_level")).isEqualTo("LOW");
    assertThat(row.get("probability")).isNull();
    assertThat(row.get("impact")).isNull();
  }

  @Test
  @DisplayName("評価したとき、RiskEvaluated（EVT-PR-005）が1回発行され、応答の評価結果ID・要求項目ID・リスクレベル・評価者・保存した評価日時を持つ（後置条件）")
  void shouldPublishRiskEvaluatedOnce() throws Exception {
    MvcResult result = put(body(PO_ID, RiskLevel.HIGH));

    assertThat(RECORDED_EVENTS).hasSize(1);
    RiskEvaluated event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(json(result), "$.id");
    assertThat(String.valueOf(event.riskId().value())).isEqualTo(responseId);
    assertThat(event.backlogItemId()).isEqualTo(backlogItemId);
    assertThat(event.riskLevel()).isEqualTo(RiskLevel.HIGH);
    assertThat(event.evaluatedBy()).isEqualTo(PO_ID);
    // 評価日時はマイクロ秒に切り捨ててから保存するため、DB を往復した値と完全に一致する
    assertThat(event.evaluatedAt()).isEqualTo(dateTime(singleAssessmentRowInDb(), "evaluated_at"));
  }

  @Test
  @DisplayName("応答の評価日時は、DBに保存した評価日時と完全に一致する（マイクロ秒への切り捨て、spec 実装方針）")
  void shouldReturnEvaluatedAtEqualToStored() throws Exception {
    MvcResult result = put(body(PO_ID, RiskLevel.HIGH));

    LocalDateTime responded = LocalDateTime.parse(JsonPath.read(json(result), "$.evaluatedAt"));
    assertThat(responded).isEqualTo(dateTime(singleAssessmentRowInDb(), "evaluated_at"));
  }

  @Test
  @DisplayName("評価し直したとき、行は1つのまま同じ評価結果ID（応答のID）でリスクレベル・発生確率・影響度が新しい値・version 1になり、作成日時は変わらず、イベントは評価ごとに発行される（BUC-PR-02 アクティビティ6、M7）")
  void shouldUpdateSameAssessmentOnReevaluation() throws Exception {
    MvcResult first = put(body(PO_ID, RiskLevel.HIGH));
    Map<String, Object> firstRow = singleAssessmentRowInDb();

    MvcResult second = put(body(DEVELOPER_ID, "\"LOW\"", "0.1", "2"));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleAssessmentRowInDb();
    assertThat(row.get("risk_level")).isEqualTo("LOW");
    assertThat(decimal(row, "probability")).isEqualByComparingTo("0.10");
    assertThat(decimal(row, "impact")).isEqualByComparingTo("2.00");
    assertThat(number(row, "evaluated_by")).isEqualTo(DEVELOPER_ID.value());
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(firstRow, "created_at"));
    assertThat(dateTime(row, "evaluated_at"))
        .isAfterOrEqualTo(dateTime(firstRow, "evaluated_at"));
    assertThat(JsonPath.<String>read(json(second), "$.id"))
        .isEqualTo(JsonPath.<String>read(json(first), "$.id"));
    assertThat(RECORDED_EVENTS)
        .extracting(RiskEvaluated::riskLevel)
        .containsExactly(RiskLevel.HIGH, RiskLevel.LOW);
    assertThat(RECORDED_EVENTS)
        .extracting(RiskEvaluated::riskId)
        .containsOnly(RECORDED_EVENTS.get(0).riskId());
  }

  @Test
  @DisplayName("発生確率・影響度を省略して評価し直したとき、行の発生確率・影響度は前回の値を残さずNULLになる（PUTの置き換え、計画の設計判断）")
  void shouldClearOmittedValuesOnReevaluation() throws Exception {
    put(body(PO_ID, RiskLevel.HIGH));

    MvcResult second = put(body(PO_ID, "\"MEDIUM\"", null, null));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleAssessmentRowInDb();
    assertThat(row.get("risk_level")).isEqualTo("MEDIUM");
    assertThat(row.get("probability")).isNull();
    assertThat(row.get("impact")).isNull();
  }

  @Test
  @DisplayName("3つのリスクレベルのどれでも200で評価でき、DBに同じコード値が入る（UC-PR-006 制約1）")
  void shouldAcceptAllRiskLevels() throws Exception {
    for (RiskLevel level : RiskLevel.values()) {
      MvcResult result = put(body(PO_ID, level));

      assertThat(result.getResponse().getStatus()).as("level %s", level).isEqualTo(200);
      assertThat(singleAssessmentRowInDb().get("risk_level")).isEqualTo(level.name());
    }
  }

  @Test
  @DisplayName("価値を評価済みの要求項目のリスクを評価しても、priority_scoresの行（価値スコア・評価者・評価日時・version）は変わらない（M10）")
  void shouldNotChangePriorityScore() throws Exception {
    assertThat(putValueScore(7).getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> before = scoreRowsInDb();
    assertThat(before).hasSize(1);

    MvcResult result = put(body(PO_ID, RiskLevel.HIGH));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(scoreRowsInDb()).isEqualTo(before);
  }

  // ---- 入力エラー（代替フロー4a・制約1、INF-PR-04 の範囲） ----

  @Test
  @DisplayName("リスクレベルが未設定（省略・null）・3つのコード値以外のとき、400となり行は作られずイベントも発行されない（代替フロー4a、制約1）")
  void shouldRejectInvalidRiskLevels() throws Exception {
    assertNotEvaluated(put("{\"actorEmployeeId\":\"%d\"}".formatted(PO_ID.value())), 400);
    for (String token : List.of("null", "\"UNKNOWN\"", "\"高\"")) {
      assertNotEvaluated(put(body(PO_ID, token, "0.3", "7.5")), 400);
    }
  }

  @Test
  @DisplayName("発生確率・影響度が範囲外のとき、400となり行は作られずイベントも発行されない（INF-PR-04 0〜1・1〜10）")
  void shouldRejectOutOfRangeValues() throws Exception {
    BigDecimal step = BigDecimal.ONE.movePointLeft(RiskAssessment.FRACTION_DIGITS);
    String probabilityAboveMax =
        new BigDecimal(RiskAssessment.PROBABILITY_MAX).add(step).toPlainString();
    String impactBelowMin = new BigDecimal(RiskAssessment.IMPACT_MIN).subtract(step).toPlainString();

    assertNotEvaluated(put(body(PO_ID, "\"HIGH\"", probabilityAboveMax, "7.5")), 400);
    assertNotEvaluated(put(body(PO_ID, "\"HIGH\"", "0.3", impactBelowMin)), 400);
  }

  @Test
  @DisplayName("評価済みの要求項目に未知のリスクレベルを送ったとき、400となり行は元のレベル・versionのままでイベントも増えない")
  void shouldKeepAssessmentOnInvalidReevaluation() throws Exception {
    put(body(PO_ID, RiskLevel.HIGH));

    MvcResult result = put(body(PO_ID, "\"UNKNOWN\"", "0.3", "7.5"));

    assertProblem(result, 400);
    Map<String, Object> row = singleAssessmentRowInDb();
    assertThat(row.get("risk_level")).isEqualTo("HIGH");
    assertThat(number(row, "version")).isZero();
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("要求項目IDが数値でないとき、400となりイベントも発行されない")
  void shouldRejectNonNumericBacklogItemId() throws Exception {
    assertNotEvaluated(put("abc", body(PO_ID, RiskLevel.HIGH)), 400);
  }

  // ---- 権限（所属チームの PO と開発者のみ、ACT-02・ACT-04） ----

  @Test
  @DisplayName("SM・チーム外の従業員・別チームのPOが評価したとき、403となり行は作られずイベントも発行されない")
  void shouldRejectOtherEmployees() throws Exception {
    for (SnowflakeId actor : List.of(SM_ID, OUTSIDER_ID, OTHER_TEAM_PO_ID)) {
      assertNotEvaluated(put(body(actor, RiskLevel.HIGH)), 403);
    }
  }

  @Test
  @DisplayName("論理削除済みのプロダクトのチームに属する要求項目は、そのチームのPO・開発者でも403となり行は作られない")
  void shouldRejectWhenProductDeleted() throws Exception {
    SnowflakeId deletedProductTeamId = createTeam(PO_ID, CREATED_AT.plusDays(1));
    SnowflakeId itemOfDeletedProduct = createBacklogItem(deletedProductTeamId);

    for (SnowflakeId actor : List.of(PO_ID, DEVELOPER_ID)) {
      MvcResult result =
          put(String.valueOf(itemOfDeletedProduct.value()), body(actor, RiskLevel.HIGH));

      assertProblem(result, 403);
    }
    assertThat(assessmentRowsInDb(itemOfDeletedProduct)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（評価対象の要求項目が存在すること） ----

  @Test
  @DisplayName("存在しない要求項目を評価したとき、404となりdetailに要求項目IDを含み、行は作られずイベントも発行されない（前置条件）")
  void shouldRejectMissingBacklogItem() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = put(String.valueOf(missingId.value()), body(PO_ID, RiskLevel.HIGH));

    assertProblem(result, 404);
    assertThat(JsonPath.<String>read(json(result), "$.detail"))
        .contains(String.valueOf(missingId.value()));
    assertThat(assessmentRowsInDb(missingId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
