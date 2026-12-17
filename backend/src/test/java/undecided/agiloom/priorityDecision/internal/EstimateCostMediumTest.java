package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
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
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostEstimated;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * コスト見積り（UC-PR-007 コストを見積もる）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam・BacklogItem を用意し、コスト見積り API（PUT）から、要求項目の照会ポートの実装（requirementBacklog 側の
 * PriorityDecisionBacklogItemQueryImpl）、チーム単位の開発者の判定ポートの実装（productDiscovery 側の PriorityDecisionRoleCheckImpl）、
 * cost_estimates の行の登録・更新、EVT-PR-006（{@link CostEstimated}）の受信までを通して確かめる。開発者だけに許し、PO・SM は 403 に
 * する（関連アクター ACT-04、docs/plans/issue-1022-plan.md M2）。テストの準備のためだけに他モジュールのリポジトリとエンティティを使う
 * （EvaluateRiskMediumTest と同じ方法。BacklogItem のリポジトリはパッケージプライベートのため EntityManager で保存する）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, EstimateCostMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("コスト見積りの統合テスト（UC-PR-007）")
class EstimateCostMediumTest {

  static final List<CostEstimated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    CostEstimatedRecorder costEstimatedRecorder() {
      return new CostEstimatedRecorder();
    }
  }

  static class CostEstimatedRecorder {
    @EventListener
    void on(CostEstimated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_400_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_400_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_400_003L);
  private static final SnowflakeId SECOND_DEVELOPER_ID = SnowflakeId.of(1_400_004L);
  private static final SnowflakeId OTHER_TEAM_PO_ID = SnowflakeId.of(1_400_005L);
  private static final SnowflakeId OTHER_TEAM_DEVELOPER_ID = SnowflakeId.of(1_400_006L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_400_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 4_000_000L;

  /** PO_ID が PO、DEVELOPER_ID・SECOND_DEVELOPER_ID が開発者のチームに属する要求項目。 */
  private SnowflakeId backlogItemId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    SnowflakeId teamId =
        createTeam(PO_ID, List.of(DEVELOPER_ID, SECOND_DEVELOPER_ID), null);
    createTeam(OTHER_TEAM_PO_ID, List.of(OTHER_TEAM_DEVELOPER_ID), null);
    backlogItemId = createBacklogItem(teamId);
  }

  /**
   * プロダクトとチーム（PO・SM・開発者がそろい、PO・SM もメンバーに含む）を作り、チームの ID を返す。deletedAt を指定するとプロダクトを
   * 論理削除済みにする。
   */
  private SnowflakeId createTeam(
      SnowflakeId poId, List<SnowflakeId> developerIds, @Nullable LocalDateTime deletedAt) {
    Product product =
        productRepository.save(
            Product.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PRコスト見積り統合テスト用プロダクト")
                .description("UC-PR-007")
                .status(ProductStatus.ACTIVE)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .deletedAt(deletedAt)
                .build());
    List<SnowflakeId> members =
        Stream.concat(Stream.of(poId, SM_ID), developerIds.stream()).toList();
    ScrumTeam team =
        scrumTeamRepository.save(
            ScrumTeam.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PRコスト見積り統合テスト用チーム")
                .businessDomain("テスト領域")
                .poEmployeeId(poId)
                .poName("PO")
                .smEmployeeId(SM_ID)
                .smName("SM")
                .memberEmployeeIds(members)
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
            .title("コストを見積もる要求項目")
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

  /** 本文を作る。implementationCost・maintenanceCost・costUnit のトークンが null なら本文に含めない。 */
  private static String body(
      SnowflakeId actorId,
      @Nullable String implementationCost,
      @Nullable String maintenanceCost,
      @Nullable String costUnitToken) {
    StringBuilder body =
        new StringBuilder("{\"actorEmployeeId\":\"%d\"".formatted(actorId.value()));
    if (implementationCost != null) {
      body.append(",\"implementationCost\":").append(implementationCost);
    }
    if (maintenanceCost != null) {
      body.append(",\"maintenanceCost\":").append(maintenanceCost);
    }
    if (costUnitToken != null) {
      body.append(",\"costUnit\":").append(costUnitToken);
    }
    return body.append("}").toString();
  }

  private static String body(SnowflakeId actorId, CostUnit unit) {
    return body(actorId, "5", "3", "\"" + unit.name() + "\"");
  }

  private MvcResult put(String targetBacklogItemId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/backlog-items/" + targetBacklogItemId + "/cost-estimate")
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

  /** 同じ要求項目の価値の評価（UC-PR-004、PO）またはリスク評価（UC-PR-006、PO）を行う。 */
  private MvcResult putOther(String path, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.put(
                        "/api/v1/backlog-items/" + backlogItemId.value() + "/" + path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    entityManager.flush();
    return result;
  }

  /**
   * 要求項目のコスト見積りの行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく要求項目 ID で
   * 行を特定する（EvaluateRiskMediumTest と同じ方法）。
   */
  private List<Map<String, Object>> estimateRowsInDb(SnowflakeId targetBacklogItemId) {
    return jdbcTemplate.queryForList(
        "SELECT implementation_cost, maintenance_cost, cost_unit, estimated_by, estimated_at,"
            + " version, created_at, updated_at FROM undecided_ag.cost_estimates"
            + " WHERE backlog_item_id = ?",
        targetBacklogItemId.value());
  }

  private Map<String, Object> singleEstimateRowInDb() {
    List<Map<String, Object>> rows = estimateRowsInDb(backlogItemId);
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private List<Map<String, Object>> scoreRowsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT value_score, evaluated_by, evaluated_at, version"
            + " FROM undecided_ag.priority_scores WHERE backlog_item_id = ?",
        backlogItemId.value());
  }

  private List<Map<String, Object>> riskRowsInDb() {
    return jdbcTemplate.queryForList(
        "SELECT risk_level, probability, impact, evaluated_by, evaluated_at, version"
            + " FROM undecided_ag.risk_assessments WHERE backlog_item_id = ?",
        backlogItemId.value());
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static LocalDateTime dateTime(Map<String, Object> row, String column) {
    return ((Timestamp) Objects.requireNonNull(row.get(column))).toLocalDateTime();
  }

  private static String json(MvcResult result) throws Exception {
    return result.getResponse().getContentAsString();
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> problem = JsonPath.read(json(result), "$");
    assertThat(problem).containsKeys("title", "status", "detail");
    assertThat(problem).doesNotContainKeys("trace", "stackTrace", "exception");
  }

  /** エラー応答で、対象の要求項目の見積りの行が作られず、イベントも発行されていないことを確かめる。 */
  private void assertNotEstimated(MvcResult result, int status) throws Exception {
    assertProblem(result, status);
    assertThat(estimateRowsInDb(backlogItemId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー2〜6、後置条件、BUC-PR-02 制約2） ----

  @Test
  @DisplayName("所属チームの開発者が見積りのない要求項目を見積もったとき、200を返し、cost_estimatesに実装コスト・維持コスト・単位・見積もり者・見積もり日時の行が1つでき、version 0になる")
  void shouldRegisterEstimate() throws Exception {
    MvcResult result = put(body(DEVELOPER_ID, CostUnit.STORY_POINT));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleEstimateRowInDb();
    assertThat(number(row, "implementation_cost")).isEqualTo(5);
    assertThat(number(row, "maintenance_cost")).isEqualTo(3);
    assertThat(row.get("cost_unit")).isEqualTo("STORY_POINT");
    assertThat(number(row, "estimated_by")).isEqualTo(DEVELOPER_ID.value());
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(row, "estimated_at"));
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "estimated_at"));
    String response = json(result);
    assertThat(JsonPath.<Object>read(response, "$.id")).isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(response, "$.backlogItemId"))
        .isEqualTo(String.valueOf(backlogItemId.value()));
    assertThat(JsonPath.<Object>read(response, "$.implementationCost")).isEqualTo(5);
    assertThat(JsonPath.<Object>read(response, "$.maintenanceCost")).isEqualTo(3);
    assertThat(JsonPath.<Object>read(response, "$.costUnit")).isEqualTo("STORY_POINT");
    assertThat(JsonPath.<Object>read(response, "$.estimatedBy"))
        .isEqualTo(String.valueOf(DEVELOPER_ID.value()));
  }

  @Test
  @DisplayName("維持コストを省略して見積もったとき、200を返し、行の維持コストはNULLになる（必須は実装コストだけ、M3）")
  void shouldRegisterWithoutMaintenanceCost() throws Exception {
    MvcResult result = put(body(DEVELOPER_ID, "8", null, "\"PERSON_DAY\""));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleEstimateRowInDb();
    assertThat(number(row, "implementation_cost")).isEqualTo(8);
    assertThat(row.get("maintenance_cost")).isNull();
    assertThat(row.get("cost_unit")).isEqualTo("PERSON_DAY");
  }

  @Test
  @DisplayName("2つの単位のどれでも200で見積もれ、DBに同じコード値が入る（UC-PR-007 制約1、M5）")
  void shouldAcceptAllCostUnits() throws Exception {
    for (CostUnit unit : CostUnit.values()) {
      MvcResult result = put(body(DEVELOPER_ID, unit));

      assertThat(result.getResponse().getStatus()).as("unit %s", unit).isEqualTo(200);
      assertThat(singleEstimateRowInDb().get("cost_unit")).isEqualTo(unit.name());
    }
  }

  @Test
  @DisplayName("実装コスト・維持コストが上限COST_MAXでも200で見積もれ、DBに同じ値が入る（INF-PR-05 Integer、M4）")
  void shouldAcceptMaxCost() throws Exception {
    String max = String.valueOf(CostEstimate.COST_MAX);

    MvcResult result = put(body(DEVELOPER_ID, max, max, "\"STORY_POINT\""));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleEstimateRowInDb();
    assertThat(number(row, "implementation_cost")).isEqualTo(CostEstimate.COST_MAX);
    assertThat(number(row, "maintenance_cost")).isEqualTo(CostEstimate.COST_MAX);
  }

  @Test
  @DisplayName("見積もったとき、CostEstimated（EVT-PR-006）が1回発行され、応答の見積りID・要求項目ID・実装コスト・維持コスト・単位・見積もり者・保存した見積もり日時を持つ（後置条件）")
  void shouldPublishCostEstimatedOnce() throws Exception {
    MvcResult result = put(body(DEVELOPER_ID, CostUnit.STORY_POINT));

    assertThat(RECORDED_EVENTS).hasSize(1);
    CostEstimated event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(json(result), "$.id");
    assertThat(String.valueOf(event.costId().value())).isEqualTo(responseId);
    assertThat(event.backlogItemId()).isEqualTo(backlogItemId);
    assertThat(event.implementationCost()).isEqualTo(5);
    assertThat(event.maintenanceCost()).isEqualTo(3);
    assertThat(event.costUnit()).isEqualTo(CostUnit.STORY_POINT);
    assertThat(event.estimatedBy()).isEqualTo(DEVELOPER_ID);
    // 見積もり日時はマイクロ秒に切り捨ててから保存するため、DB を往復した値と完全に一致する
    assertThat(event.estimatedAt()).isEqualTo(dateTime(singleEstimateRowInDb(), "estimated_at"));
  }

  @Test
  @DisplayName("応答の見積もり日時は、DBに保存した見積もり日時と完全に一致する（マイクロ秒への切り捨て、#1287）")
  void shouldReturnEstimatedAtEqualToStored() throws Exception {
    MvcResult result = put(body(DEVELOPER_ID, CostUnit.PERSON_DAY));

    LocalDateTime responded = LocalDateTime.parse(JsonPath.read(json(result), "$.estimatedAt"));
    assertThat(responded).isEqualTo(dateTime(singleEstimateRowInDb(), "estimated_at"));
  }

  @Test
  @DisplayName("見積もり直したとき、409にせず200を返し、行は1つのまま同じ見積りID（応答のID）で実装コスト・維持コスト・単位・見積もり者が新しい値・version 1になり、作成日時は変わらず、イベントは見積もりごとに発行される（INF-PR-05 見積もり済み → 見積もり済み、M6・M10）")
  void shouldUpdateSameEstimateOnReestimation() throws Exception {
    MvcResult first = put(body(DEVELOPER_ID, CostUnit.STORY_POINT));
    Map<String, Object> firstRow = singleEstimateRowInDb();

    MvcResult second = put(body(SECOND_DEVELOPER_ID, "13", "2", "\"PERSON_DAY\""));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleEstimateRowInDb();
    assertThat(number(row, "implementation_cost")).isEqualTo(13);
    assertThat(number(row, "maintenance_cost")).isEqualTo(2);
    assertThat(row.get("cost_unit")).isEqualTo("PERSON_DAY");
    assertThat(number(row, "estimated_by")).isEqualTo(SECOND_DEVELOPER_ID.value());
    assertThat(number(row, "version")).isEqualTo(1);
    assertThat(dateTime(row, "created_at")).isEqualTo(dateTime(firstRow, "created_at"));
    assertThat(dateTime(row, "estimated_at"))
        .isAfterOrEqualTo(dateTime(firstRow, "estimated_at"));
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "estimated_at"));
    assertThat(JsonPath.<String>read(json(second), "$.id"))
        .isEqualTo(JsonPath.<String>read(json(first), "$.id"));
    assertThat(RECORDED_EVENTS)
        .extracting(CostEstimated::implementationCost)
        .containsExactly(5, 13);
    assertThat(RECORDED_EVENTS)
        .extracting(CostEstimated::costId)
        .containsOnly(RECORDED_EVENTS.get(0).costId());
  }

  @Test
  @DisplayName("維持コストを省略して見積もり直したとき、行の維持コストは前回の値を残さずNULLになる（PUTの置き換え、計画の設計判断）")
  void shouldClearOmittedMaintenanceCostOnReestimation() throws Exception {
    put(body(DEVELOPER_ID, CostUnit.STORY_POINT));

    MvcResult second = put(body(DEVELOPER_ID, "8", null, "\"STORY_POINT\""));

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> row = singleEstimateRowInDb();
    assertThat(number(row, "implementation_cost")).isEqualTo(8);
    assertThat(row.get("maintenance_cost")).isNull();
  }

  @Test
  @DisplayName("価値とリスクを評価済みの要求項目のコストを見積もっても、priority_scores・risk_assessmentsの行は変わらない（M9）")
  void shouldNotChangePriorityScoreAndRiskAssessment() throws Exception {
    assertThat(
            putOther(
                    "value-score",
                    "{\"actorEmployeeId\":\"%d\",\"valueScore\":7}".formatted(PO_ID.value()))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    assertThat(
            putOther(
                    "risk-assessment",
                    "{\"actorEmployeeId\":\"%d\",\"riskLevel\":\"HIGH\"}".formatted(PO_ID.value()))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    List<Map<String, Object>> scoresBefore = scoreRowsInDb();
    List<Map<String, Object>> risksBefore = riskRowsInDb();
    assertThat(scoresBefore).hasSize(1);
    assertThat(risksBefore).hasSize(1);

    MvcResult result = put(body(DEVELOPER_ID, CostUnit.STORY_POINT));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(scoreRowsInDb()).isEqualTo(scoresBefore);
    assertThat(riskRowsInDb()).isEqualTo(risksBefore);
  }

  // ---- 入力エラー（代替フロー3a・制約1、INF-PR-05 Integer） ----

  @Test
  @DisplayName("実装コストが未入力（省略・null）のとき、400となり行は作られずイベントも発行されない（代替フロー3a、M3）")
  void shouldRejectMissingImplementationCost() throws Exception {
    assertNotEstimated(put(body(DEVELOPER_ID, null, "3", "\"STORY_POINT\"")), 400);
    assertNotEstimated(put(body(DEVELOPER_ID, "null", "3", "\"STORY_POINT\"")), 400);
  }

  @Test
  @DisplayName("単位が未設定（省略・null）・2つのコード値以外のとき、400となり行は作られずイベントも発行されない（制約1、M5）")
  void shouldRejectInvalidCostUnits() throws Exception {
    assertNotEstimated(put(body(DEVELOPER_ID, "5", "3", null)), 400);
    for (String token : List.of("null", "\"UNKNOWN\"", "\"人日\"")) {
      assertNotEstimated(put(body(DEVELOPER_ID, "5", "3", token)), 400);
    }
  }

  @Test
  @DisplayName("実装コスト・維持コストが下限より小さい（0）・小数（1.5）のとき、400となり行は作られずイベントも発行されない（INF-PR-05 Integer、M4）")
  void shouldRejectInvalidCosts() throws Exception {
    String belowMin = String.valueOf(CostEstimate.COST_MIN - 1);
    assertNotEstimated(put(body(DEVELOPER_ID, belowMin, null, "\"STORY_POINT\"")), 400);
    assertNotEstimated(put(body(DEVELOPER_ID, "5", belowMin, "\"STORY_POINT\"")), 400);
    assertNotEstimated(put(body(DEVELOPER_ID, "1.5", null, "\"STORY_POINT\"")), 400);
    assertNotEstimated(put(body(DEVELOPER_ID, "5", "1.5", "\"STORY_POINT\"")), 400);
  }

  @Test
  @DisplayName("見積もり済みの要求項目に不正な入力（未知の単位・下限より小さい実装コスト）を送ったとき、400となり行は元の値・versionのままでイベントも増えない")
  void shouldKeepEstimateOnInvalidReestimation() throws Exception {
    put(body(DEVELOPER_ID, CostUnit.STORY_POINT));

    MvcResult unknownUnit = put(body(DEVELOPER_ID, "13", "2", "\"UNKNOWN\""));
    MvcResult belowMin =
        put(
            body(
                DEVELOPER_ID,
                String.valueOf(CostEstimate.COST_MIN - 1),
                "2",
                "\"PERSON_DAY\""));

    assertProblem(unknownUnit, 400);
    assertProblem(belowMin, 400);
    Map<String, Object> row = singleEstimateRowInDb();
    assertThat(number(row, "implementation_cost")).isEqualTo(5);
    assertThat(number(row, "maintenance_cost")).isEqualTo(3);
    assertThat(row.get("cost_unit")).isEqualTo("STORY_POINT");
    assertThat(number(row, "version")).isZero();
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("要求項目ID・操作者IDが数値でないとき、400となり行は作られずイベントも発行されない")
  void shouldRejectNonNumericIds() throws Exception {
    assertNotEstimated(put("abc", body(DEVELOPER_ID, CostUnit.STORY_POINT)), 400);
    assertNotEstimated(
        put("{\"actorEmployeeId\":\"xyz\",\"implementationCost\":5,\"costUnit\":\"STORY_POINT\"}"),
        400);
  }

  // ---- 権限（所属チームの開発者のみ、ACT-04、M2） ----

  @Test
  @DisplayName("所属チームのPO・SM・チーム外の従業員・別チームのPO・別チームの開発者が見積もったとき、403となり行は作られずイベントも発行されない（M2）")
  void shouldRejectNonDevelopers() throws Exception {
    for (SnowflakeId actor :
        List.of(PO_ID, SM_ID, OUTSIDER_ID, OTHER_TEAM_PO_ID, OTHER_TEAM_DEVELOPER_ID)) {
      assertNotEstimated(put(body(actor, CostUnit.STORY_POINT)), 403);
    }
  }

  @Test
  @DisplayName("論理削除済みのプロダクトのチームに属する要求項目は、そのチームの開発者でも403となり行は作られない")
  void shouldRejectWhenProductDeleted() throws Exception {
    SnowflakeId deletedProductTeamId =
        createTeam(PO_ID, List.of(DEVELOPER_ID), CREATED_AT.plusDays(1));
    SnowflakeId itemOfDeletedProduct = createBacklogItem(deletedProductTeamId);

    MvcResult result =
        put(String.valueOf(itemOfDeletedProduct.value()), body(DEVELOPER_ID, CostUnit.STORY_POINT));

    assertProblem(result, 403);
    assertThat(estimateRowsInDb(itemOfDeletedProduct)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件（見積もり対象の要求項目が存在すること） ----

  @Test
  @DisplayName("存在しない要求項目を見積もったとき、開発者でなくても404となりdetailに要求項目IDを含み、行は作られずイベントも発行されない（前置条件、404 → 403 の順）")
  void shouldRejectMissingBacklogItem() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    for (SnowflakeId actor : List.of(DEVELOPER_ID, OUTSIDER_ID)) {
      MvcResult result = put(String.valueOf(missingId.value()), body(actor, CostUnit.STORY_POINT));

      assertProblem(result, 404);
      assertThat(JsonPath.<String>read(json(result), "$.detail"))
          .contains(String.valueOf(missingId.value()));
    }
    assertThat(estimateRowsInDb(missingId)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
