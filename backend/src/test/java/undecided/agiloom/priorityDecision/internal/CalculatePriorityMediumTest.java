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
import java.util.stream.Collectors;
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
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;
import undecided.agiloom.priorityDecision.spi.PriorityCalculated;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.agiloom.productDiscovery.internal.ProductRepository;
import undecided.agiloom.productDiscovery.internal.ScrumTeamRepository;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位の計算（UC-PR-008 優先順位を計算する）の統合テスト。
 *
 * <p>実際の Product・ScrumTeam・BacklogItem と、評価基準・価値スコア・Kano 分類結果・リスク評価結果・コスト見積りを用意し、優先順位
 * 計算 API（POST）から、チームのプロダクトの照会ポートの実装（productDiscovery 側の PriorityDecisionScrumTeamQueryImpl）、計算対象の
 * 要求項目の照会ポートの実装（requirementBacklog 側の PriorityDecisionBacklogItemQueryImpl）、チーム単位の PO の判定ポートの実装
 * （PriorityDecisionRoleCheckImpl）、priority_scores の行の更新、EVT-PR-007（{@link PriorityCalculated}）の受信までを通して確かめる。
 * 計算できるのはチームの PO だけ（関連アクター ACT-02）。評価の準備は、このテストの関心でないため、同じモジュールのリポジトリで直接
 * 保存する。BacklogItem のリポジトリはパッケージプライベートのため EntityManager で保存する（EstimateCostMediumTest と同じ方法）。
 * 評価基準の重みは価値40・Kano20・リスク20・コスト20で、要求項目 A は 100.00（1位）、B は 5.00（2位）になる
 * （docs/plans/issue-1023-plan.md C4 の例）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, CalculatePriorityMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("優先順位の計算の統合テスト（UC-PR-008）")
class CalculatePriorityMediumTest {

  static final List<PriorityCalculated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    PriorityCalculatedRecorder priorityCalculatedRecorder() {
      return new PriorityCalculatedRecorder();
    }
  }

  static class PriorityCalculatedRecorder {
    @EventListener
    void on(PriorityCalculated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PO_ID = SnowflakeId.of(1_500_001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(1_500_002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(1_500_003L);
  private static final SnowflakeId EVALUATOR_ID = SnowflakeId.of(1_500_004L);
  private static final SnowflakeId OTHER_TEAM_PO_ID = SnowflakeId.of(1_500_005L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1_500_999L);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime EVALUATED_AT = LocalDateTime.of(2026, 12, 10, 10, 0);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ProductRepository productRepository;
  @Autowired private ScrumTeamRepository scrumTeamRepository;
  @Autowired private EvaluationCriteriaRepository evaluationCriteriaRepository;
  @Autowired private PriorityScoreRepository priorityScoreRepository;
  @Autowired private KanoClassificationResultRepository kanoClassificationResultRepository;
  @Autowired private RiskAssessmentRepository riskAssessmentRepository;
  @Autowired private CostEstimateRepository costEstimateRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 5_000_000L;

  /** PO_ID が PO、DEVELOPER_ID が開発者のチーム。評価基準が定義済みのプロダクトに属する。 */
  private SnowflakeId teamId;

  /** OTHER_TEAM_PO_ID が PO の別のチーム（同じプロダクト）。 */
  private SnowflakeId otherTeamId;

  /** 最良の評価がそろった要求項目（100.00、1位）。 */
  private SnowflakeId itemA;

  /** 最低の評価がそろった要求項目（5.00、2位）。 */
  private SnowflakeId itemB;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    Product product = createProduct(null);
    teamId = createTeam(product, PO_ID);
    otherTeamId = createTeam(product, OTHER_TEAM_PO_ID);
    defineCriteria(product.getId());
    itemA = createBacklogItem(teamId, BacklogItemStatus.READY);
    itemB = createBacklogItem(teamId, BacklogItemStatus.SUGGESTED);
    evaluate(itemA, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1);
    evaluate(itemB, 1, KanoCategory.REVERSE, RiskLevel.HIGH, 4);
    entityManager.flush();
  }

  private Product createProduct(@Nullable LocalDateTime deletedAt) {
    return productRepository.save(
        Product.builder()
            .id(SnowflakeId.of(nextId++))
            .name("PR優先順位計算統合テスト用プロダクト")
            .description("UC-PR-008")
            .status(ProductStatus.ACTIVE)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .deletedAt(deletedAt)
            .build());
  }

  /** プロダクトのチーム（PO・SM・開発者がそろい、PO・SM もメンバーに含む）を作り、チームの ID を返す。 */
  private SnowflakeId createTeam(Product product, SnowflakeId poId) {
    List<SnowflakeId> members = Stream.of(poId, SM_ID, DEVELOPER_ID).toList();
    ScrumTeam team =
        scrumTeamRepository.save(
            ScrumTeam.builder()
                .id(SnowflakeId.of(nextId++))
                .name("PR優先順位計算統合テスト用チーム")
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

  /** 重みが価値40・Kano20・リスク20・コスト20の評価基準を定義する。 */
  private void defineCriteria(SnowflakeId productId) {
    evaluationCriteriaRepository.saveAndFlush(
        EvaluationCriteria.define(
            SnowflakeId.of(nextId++),
            productId,
            List.of(
                criterion(EvaluationCategory.VALUE, "顧客価値", "40"),
                criterion(EvaluationCategory.KANO, "Kano分類", "20"),
                criterion(EvaluationCategory.RISK, "技術リスク", "20"),
                criterion(EvaluationCategory.COST, "開発コスト", "20")),
            null,
            PO_ID,
            CREATED_AT));
  }

  private EvaluationCriterionItem criterion(EvaluationCategory category, String name, String weight) {
    return EvaluationCriterionItem.define(
        SnowflakeId.of(nextId++), category, name, new BigDecimal(weight));
  }

  private SnowflakeId createBacklogItem(SnowflakeId scrumTeamId, BacklogItemStatus status) {
    BacklogItem item =
        BacklogItem.builder()
            .id(SnowflakeId.of(nextId++))
            .title("優先順位を計算する要求項目")
            .creatorName("PO")
            .creatorEmployeeId(PO_ID)
            .scrumTeamId(scrumTeamId)
            .status(status)
            .value(50)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build();
    entityManager.persist(item);
    entityManager.flush();
    return item.getId();
  }

  private void evaluateValue(SnowflakeId backlogItemId, int valueScore) {
    priorityScoreRepository.saveAndFlush(
        PriorityScore.evaluate(
            SnowflakeId.of(nextId++), backlogItemId, valueScore, EVALUATOR_ID, EVALUATED_AT));
  }

  /** 4 つの評価（価値・Kano・リスク・コスト）をそろえる。 */
  private void evaluate(
      SnowflakeId backlogItemId, int valueScore, KanoCategory kano, RiskLevel risk, int cost) {
    evaluateValue(backlogItemId, valueScore);
    kanoClassificationResultRepository.saveAndFlush(
        KanoClassificationResult.classify(
            SnowflakeId.of(nextId++), backlogItemId, kano, EVALUATOR_ID, EVALUATED_AT));
    riskAssessmentRepository.saveAndFlush(
        RiskAssessment.evaluate(
            SnowflakeId.of(nextId++), backlogItemId, risk, null, null, EVALUATOR_ID, EVALUATED_AT));
    costEstimateRepository.saveAndFlush(
        CostEstimate.estimate(
            SnowflakeId.of(nextId++),
            backlogItemId,
            cost,
            null,
            CostUnit.STORY_POINT,
            EVALUATOR_ID,
            EVALUATED_AT));
  }

  private static String body(SnowflakeId actorId) {
    return "{\"actorEmployeeId\":\"%d\"}".formatted(actorId.value());
  }

  private MvcResult post(String targetTeamId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/scrum-teams/" + targetTeamId + "/priority-calculations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の変更を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(SnowflakeId actorId) throws Exception {
    return post(String.valueOf(teamId.value()), body(actorId));
  }

  /**
   * 要求項目の優先順位スコアの行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく要求項目 ID
   * で行を特定する（EstimateCostMediumTest と同じ方法）。
   */
  private Map<String, Object> scoreRow(SnowflakeId backlogItemId) {
    List<Map<String, Object>> rows =
        jdbcTemplate.queryForList(
            "SELECT value_score, status, evaluated_by, evaluated_at, calculated_score, priority,"
                + " calculated_by, calculated_at, version, created_at, updated_at"
                + " FROM undecided_ag.priority_scores WHERE backlog_item_id = ?",
            backlogItemId.value());
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static BigDecimal decimal(Map<String, Object> row, String column) {
    return (BigDecimal) Objects.requireNonNull(row.get(column));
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

  /** 要求項目の行に計算結果がなく、状態が評価中のままであることを確かめる。 */
  private void assertNotCalculated(SnowflakeId backlogItemId) {
    Map<String, Object> row = scoreRow(backlogItemId);
    assertThat(row.get("calculated_score")).isNull();
    assertThat(row.get("priority")).isNull();
    assertThat(row.get("calculated_by")).isNull();
    assertThat(row.get("calculated_at")).isNull();
    assertThat(row.get("status")).isEqualTo("EVALUATING");
    assertThat(number(row, "version")).isZero();
  }

  /** エラー応答で、計算対象の行が更新されず、イベントも発行されていないことを確かめる。 */
  private void assertRejected(MvcResult result, int status) throws Exception {
    assertProblem(result, status);
    assertNotCalculated(itemA);
    assertNotCalculated(itemB);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー2〜5、後置条件） ----

  @Test
  @DisplayName("チームのPOが計算したとき、200を返し、対象の行すべてに計算スコア・優先順位・計算者・計算日時が入り、状態は未決定（UNDECIDED）、versionは1になる（C1・C4・C5・C6）")
  void shouldCalculateAndPersist() throws Exception {
    MvcResult result = post(PO_ID);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> a = scoreRow(itemA);
    assertThat(decimal(a, "calculated_score")).isEqualByComparingTo("100.00");
    assertThat(number(a, "priority")).isEqualTo(1);
    assertThat(number(a, "calculated_by")).isEqualTo(PO_ID.value());
    assertThat(a.get("status")).isEqualTo("UNDECIDED");
    assertThat(number(a, "version")).isEqualTo(1);
    Map<String, Object> b = scoreRow(itemB);
    assertThat(decimal(b, "calculated_score")).isEqualByComparingTo("5.00");
    assertThat(number(b, "priority")).isEqualTo(2);
    assertThat(number(b, "calculated_by")).isEqualTo(PO_ID.value());
    assertThat(b.get("status")).isEqualTo("UNDECIDED");
    assertThat(dateTime(b, "calculated_at")).isEqualTo(dateTime(a, "calculated_at"));
    assertThat(dateTime(a, "updated_at")).isEqualTo(dateTime(a, "calculated_at"));
  }

  @Test
  @DisplayName("計算しても、価値スコア・評価者・評価日時・作成日時は変わらない（評価の記録を上書きしない）")
  void shouldKeepEvaluation() throws Exception {
    post(PO_ID);

    Map<String, Object> a = scoreRow(itemA);
    assertThat(number(a, "value_score")).isEqualTo(10);
    assertThat(number(a, "evaluated_by")).isEqualTo(EVALUATOR_ID.value());
    assertThat(dateTime(a, "evaluated_at")).isEqualTo(EVALUATED_AT);
    assertThat(dateTime(a, "created_at")).isEqualTo(EVALUATED_AT);
  }

  @Test
  @DisplayName("応答はチームID・評価基準ID・計算者・計算日時と要求項目ごとの計算結果を持ち、DBの値と一致する（IDは文字列、計算日時はマイクロ秒に切り捨てた値、#1287、D15）")
  void shouldReturnCalculationEqualToStored() throws Exception {
    MvcResult result = post(PO_ID);

    String response = json(result);
    assertThat(JsonPath.<Object>read(response, "$.scrumTeamId"))
        .isEqualTo(String.valueOf(teamId.value()));
    assertThat(JsonPath.<Object>read(response, "$.evaluationCriteriaId")).isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(response, "$.calculatedBy"))
        .isEqualTo(String.valueOf(PO_ID.value()));
    LocalDateTime respondedAt = LocalDateTime.parse(JsonPath.read(response, "$.calculatedAt"));
    assertThat(respondedAt).isEqualTo(dateTime(scoreRow(itemA), "calculated_at"));
    List<Map<String, Object>> scores = JsonPath.read(response, "$.priorityScores");
    Map<Object, Map<String, Object>> byItem =
        scores.stream().collect(Collectors.toMap(s -> s.get("backlogItemId"), s -> s));
    assertThat(byItem).containsOnlyKeys(String.valueOf(itemA.value()), String.valueOf(itemB.value()));
    Map<String, Object> a = byItem.get(String.valueOf(itemA.value()));
    assertThat(a.get("id")).isInstanceOf(String.class);
    assertThat(new BigDecimal(a.get("calculatedScore").toString())).isEqualByComparingTo("100.00");
    assertThat(a.get("priority")).isEqualTo(1);
    assertThat(a.get("status")).isEqualTo("UNDECIDED");
  }

  @Test
  @DisplayName("計算したとき、要求項目ごとにPriorityCalculated（EVT-PR-007）が1件ずつ発行され、応答のスコアID・要求項目ID・優先順位・計算者・保存した計算日時を持つ（後置条件、C8）")
  void shouldPublishPriorityCalculatedPerItem() throws Exception {
    MvcResult result = post(PO_ID);

    assertThat(RECORDED_EVENTS).hasSize(2);
    List<Map<String, Object>> scores = JsonPath.read(json(result), "$.priorityScores");
    Map<String, String> scoreIdByItem =
        scores.stream()
            .collect(
                Collectors.toMap(
                    s -> (String) s.get("backlogItemId"), s -> (String) s.get("id")));
    LocalDateTime storedAt = dateTime(scoreRow(itemA), "calculated_at");
    Map<SnowflakeId, PriorityCalculated> events =
        RECORDED_EVENTS.stream()
            .collect(Collectors.toMap(PriorityCalculated::backlogItemId, e -> e));
    assertThat(events).containsOnlyKeys(itemA, itemB);
    PriorityCalculated a = events.get(itemA);
    assertThat(String.valueOf(a.scoreId().value()))
        .isEqualTo(scoreIdByItem.get(String.valueOf(itemA.value())));
    assertThat(a.priority()).isEqualTo(1);
    assertThat(a.calculatedBy()).isEqualTo(PO_ID);
    assertThat(a.calculatedAt()).isEqualTo(storedAt);
    assertThat(events.get(itemB).priority()).isEqualTo(2);
  }

  @Test
  @DisplayName("計算し直したとき、409にせず200を返し、状態は未決定のまま、versionは2になり、イベントは計算ごとに発行される（再計算を許す、M5）")
  void shouldAllowRecalculation() throws Exception {
    post(PO_ID);

    MvcResult second = post(PO_ID);

    assertThat(second.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> a = scoreRow(itemA);
    assertThat(a.get("status")).isEqualTo("UNDECIDED");
    assertThat(number(a, "priority")).isEqualTo(1);
    assertThat(number(a, "version")).isEqualTo(2);
    assertThat(RECORDED_EVENTS).hasSize(4);
  }

  // ---- 計算対象（チームの DONE 以外の要求項目、M3・C13） ----

  @Test
  @DisplayName("チームのDONEの要求項目と別チームの要求項目は、評価がなくても3aにせず、計算も更新もしない（M3・C13）")
  void shouldTargetOnlyNotDoneItemsOfTeam() throws Exception {
    createBacklogItem(teamId, BacklogItemStatus.DONE);
    SnowflakeId otherTeamItem = createBacklogItem(otherTeamId, BacklogItemStatus.READY);
    evaluateValue(otherTeamItem, 9);
    entityManager.flush();

    MvcResult result = post(PO_ID);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(json(result), "$.priorityScores")).hasSize(2);
    assertNotCalculated(otherTeamItem);
    assertThat(RECORDED_EVENTS)
        .extracting(PriorityCalculated::backlogItemId)
        .containsExactlyInAnyOrder(itemA, itemB);
  }

  // ---- 代替フロー3a（評価が未完了の項目がある、C7） ----

  @Test
  @DisplayName("評価が未完了の要求項目があるとき、409となり、unevaluatedItemsにその要求項目IDと欠けているカテゴリを返し、評価がそろった項目も含めて行は更新されず、イベントも発行されない（代替フロー3a）")
  void shouldRejectWhenUnevaluatedItemsExist() throws Exception {
    SnowflakeId itemC = createBacklogItem(teamId, BacklogItemStatus.READY);
    evaluateValue(itemC, 5);
    entityManager.flush();

    MvcResult result = post(PO_ID);

    assertRejected(result, 409);
    List<Map<String, Object>> items = JsonPath.read(json(result), "$.unevaluatedItems");
    assertThat(items).hasSize(1);
    assertThat(items.get(0).get("backlogItemId")).isEqualTo(String.valueOf(itemC.value()));
    assertThat(items.get(0).get("missingCategories")).isEqualTo(List.of("KANO", "RISK", "COST"));
    assertNotCalculated(itemC);
  }

  // ---- 権限（チームの PO のみ、ACT-02、C2） ----

  @Test
  @DisplayName("チームのSM・開発者・チーム外の従業員・別チームのPOが計算したとき、403となり行は更新されずイベントも発行されない（ACT-02）")
  void shouldRejectNonProductOwners() throws Exception {
    for (SnowflakeId actor : List.of(SM_ID, DEVELOPER_ID, OUTSIDER_ID, OTHER_TEAM_PO_ID)) {
      assertRejected(post(actor), 403);
    }
  }

  @Test
  @DisplayName("論理削除済みのプロダクトのチームは、そのチームのPOでも403となる（D3）")
  void shouldRejectWhenProductDeleted() throws Exception {
    Product deleted = createProduct(CREATED_AT.plusDays(1));
    SnowflakeId deletedProductTeamId = createTeam(deleted, PO_ID);
    defineCriteria(deleted.getId());

    MvcResult result = post(String.valueOf(deletedProductTeamId.value()), body(PO_ID));

    assertProblem(result, 403);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 前置条件と入力（404・400、C3・C9） ----

  @Test
  @DisplayName("存在しないチームで計算したとき、POでなくても404となりdetailにチームIDを含み、イベントも発行されない（404 → 403 の順、D2）")
  void shouldRejectMissingTeam() throws Exception {
    SnowflakeId missingTeamId = SnowflakeId.of(nextId++);

    for (SnowflakeId actor : List.of(PO_ID, OUTSIDER_ID)) {
      MvcResult result = post(String.valueOf(missingTeamId.value()), body(actor));

      assertProblem(result, 404);
      assertThat(JsonPath.<String>read(json(result), "$.detail"))
          .contains(String.valueOf(missingTeamId.value()));
    }
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("チームのプロダクトに評価基準が定義されていないとき、404となり、イベントも発行されない（前置条件、C3）")
  void shouldRejectWhenCriteriaUndefined() throws Exception {
    Product withoutCriteria = createProduct(null);
    SnowflakeId team = createTeam(withoutCriteria, PO_ID);
    SnowflakeId item = createBacklogItem(team, BacklogItemStatus.READY);
    evaluate(item, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1);
    entityManager.flush();

    MvcResult result = post(String.valueOf(team.value()), body(PO_ID));

    assertProblem(result, 404);
    assertThat(JsonPath.<String>read(json(result), "$.detail")).contains("Evaluation criteria");
    assertNotCalculated(item);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("チームID・操作者IDが数値でないとき、400となり行は更新されずイベントも発行されない（C9）")
  void shouldRejectNonNumericIds() throws Exception {
    assertRejected(post("abc", body(PO_ID)), 400);
    assertRejected(post(String.valueOf(teamId.value()), "{\"actorEmployeeId\":\"xyz\"}"), 400);
  }
}
