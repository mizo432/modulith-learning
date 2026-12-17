package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位決定の API の業務エラーのログのテスト（評価基準 UC-PR-001・UC-PR-002・UC-PR-003、価値の評価 UC-PR-004、Kano 分類
 * UC-PR-005、リスク評価 UC-PR-006、コスト見積り UC-PR-007、spec1016-task.md〜spec1022-task.md「業務エラーはメッセージID付きで WARN」）。
 *
 * <p>PriorityDecisionExceptionHandler が 400・403・404・409 に変換するすべての分岐で、ハンドラの logger に WARN のイベントが 1 件だけ
 * 記録され、そのメッセージにメッセージID（log-messages.properties に登録した ID）が含まれることを確かめる。ID が未登録のときに
 * LogIdBasedLogger が出す {@code UNDEFINED-MESSAGE} を含まないことも確かめ、ID の登録漏れを検出する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("PriorityDecisionExceptionHandlerの業務エラーのWARNログのテスト（UC-PR-001）")
class PriorityDecisionExceptionHandlerLoggingTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9101L);
  private static final String INVALID_INPUT_ID = "w.ag.pr.2001";
  private static final String PERMISSION_DENIED_ID = "w.ag.pr.2002";
  private static final String ALREADY_DEFINED_ID = "w.ag.pr.2003";
  private static final String NOT_FOUND_ID = "w.ag.pr.2004";
  private static final String UPDATE_CONFLICT_ID = "w.ag.pr.2005";
  private static final String VALUE_SCORE_CONFLICT_ID = "w.ag.pr.2006";
  private static final String KANO_CLASSIFICATION_CONFLICT_ID = "w.ag.pr.2007";
  private static final String RISK_ASSESSMENT_CONFLICT_ID = "w.ag.pr.2008";
  private static final SnowflakeId RISK_ASSESSMENT_ID = SnowflakeId.of(9601L);
  private static final String COST_ESTIMATE_CONFLICT_ID = "w.ag.pr.2009";
  private static final SnowflakeId COST_ESTIMATE_ID = SnowflakeId.of(9801L);
  private static final String VALID_COST_ESTIMATE_BODY =
      "{\"actorEmployeeId\":\"8001\",\"implementationCost\":5,\"maintenanceCost\":3,"
          + "\"costUnit\":\"STORY_POINT\"}";
  private static final String VALID_RISK_ASSESSMENT_BODY =
      "{\"actorEmployeeId\":\"8001\",\"riskLevel\":\"HIGH\",\"probability\":0.3,\"impact\":7.5}";
  private static final SnowflakeId KANO_RESULT_ID = SnowflakeId.of(9401L);
  private static final String VALID_KANO_CATEGORY_BODY =
      "{\"actorEmployeeId\":\"8001\",\"kanoCategory\":\"ATTRACTIVE\"}";
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId SCORE_ID = SnowflakeId.of(9301L);
  private static final String VALID_VALUE_SCORE_BODY =
      "{\"actorEmployeeId\":\"8001\",\"valueScore\":7}";
  private static final String VALID_UPDATE_BODY =
      "{\"actorEmployeeId\":\"8001\",\"reason\":\"コストを重視する\",\"items\":["
          + "{\"category\":\"VALUE\",\"name\":\"顧客価値\",\"weight\":30},"
          + "{\"category\":\"KANO\",\"name\":\"Kano分類\",\"weight\":20},"
          + "{\"category\":\"RISK\",\"name\":\"技術リスク\",\"weight\":10},"
          + "{\"category\":\"COST\",\"name\":\"開発コスト\",\"weight\":40}]}";
  private static final String VALID_BODY =
      "{\"actorEmployeeId\":\"8001\",\"items\":["
          + "{\"category\":\"VALUE\",\"name\":\"顧客価値\",\"weight\":40},"
          + "{\"category\":\"KANO\",\"name\":\"Kano分類\",\"weight\":20},"
          + "{\"category\":\"RISK\",\"name\":\"技術リスク\",\"weight\":25},"
          + "{\"category\":\"COST\",\"name\":\"開発コスト\",\"weight\":15}]}";

  @Mock private DefineEvaluationCriteriaCommandService defineEvaluationCriteriaCommandService;
  @Mock private UpdateEvaluationCriteriaCommandService updateEvaluationCriteriaCommandService;
  @Mock private EvaluationCriteriaQueryService evaluationCriteriaQueryService;
  @Mock private EvaluateValueCommandService evaluateValueCommandService;
  @Mock private ClassifyKanoCategoryCommandService classifyKanoCategoryCommandService;
  @Mock private EvaluateRiskCommandService evaluateRiskCommandService;
  @Mock private EstimateCostCommandService estimateCostCommandService;

  private MockMvc mockMvc;
  private MockMvc queryMockMvc;
  private MockMvc valueScoreMockMvc;
  private MockMvc kanoCategoryMockMvc;
  private MockMvc riskAssessmentMockMvc;
  private MockMvc costEstimateMockMvc;
  private Logger logger;
  private ListAppender<ILoggingEvent> appender;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new EvaluationCriteriaCommandController(
                    defineEvaluationCriteriaCommandService,
                    updateEvaluationCriteriaCommandService,
                    evaluationCriteriaQueryService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
    queryMockMvc =
        MockMvcBuilders.standaloneSetup(
                new EvaluationCriteriaQueryController(evaluationCriteriaQueryService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
    valueScoreMockMvc =
        MockMvcBuilders.standaloneSetup(new PriorityScoreCommandController(evaluateValueCommandService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
    kanoCategoryMockMvc =
        MockMvcBuilders.standaloneSetup(
                new KanoClassificationResultCommandController(classifyKanoCategoryCommandService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
    riskAssessmentMockMvc =
        MockMvcBuilders.standaloneSetup(new RiskAssessmentCommandController(evaluateRiskCommandService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
    costEstimateMockMvc =
        MockMvcBuilders.standaloneSetup(new CostEstimateCommandController(estimateCostCommandService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
    logger = (Logger) LoggerFactory.getLogger(PriorityDecisionExceptionHandler.class);
    appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    logger.setLevel(Level.DEBUG);
  }

  @AfterEach
  void tearDown() {
    logger.detachAppender(appender);
    logger.setLevel(null);
  }

  private MvcResult post(String productId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/products/" + productId + "/evaluation-criteria")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(String body) throws Exception {
    return post(String.valueOf(PRODUCT_ID.value()), body);
  }

  private MvcResult put(String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put(
                    "/api/v1/products/" + PRODUCT_ID.value() + "/evaluation-criteria")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult putValueScore(String backlogItemId, String body) throws Exception {
    return valueScoreMockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/backlog-items/" + backlogItemId + "/value-score")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult putValueScore(String body) throws Exception {
    return putValueScore(String.valueOf(BACKLOG_ITEM_ID.value()), body);
  }

  private MvcResult putKanoCategory(String backlogItemId, String body) throws Exception {
    return kanoCategoryMockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/backlog-items/" + backlogItemId + "/kano-category")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult putKanoCategory(String body) throws Exception {
    return putKanoCategory(String.valueOf(BACKLOG_ITEM_ID.value()), body);
  }

  private MvcResult putRiskAssessment(String backlogItemId, String body) throws Exception {
    return riskAssessmentMockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/backlog-items/" + backlogItemId + "/risk-assessment")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult putRiskAssessment(String body) throws Exception {
    return putRiskAssessment(String.valueOf(BACKLOG_ITEM_ID.value()), body);
  }

  private MvcResult putCostEstimate(String backlogItemId, String body) throws Exception {
    return costEstimateMockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/backlog-items/" + backlogItemId + "/cost-estimate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult putCostEstimate(String body) throws Exception {
    return putCostEstimate(String.valueOf(BACKLOG_ITEM_ID.value()), body);
  }

  private MvcResult get(String productId) throws Exception {
    return queryMockMvc
        .perform(
            MockMvcRequestBuilders.get("/api/v1/products/" + productId + "/evaluation-criteria"))
        .andReturn();
  }

  /** ハンドラの logger に、指定したメッセージID を含む WARN のイベントが 1 件だけ記録されたことを確かめ、そのメッセージを返す。 */
  private String assertSingleWarnWithId(String messageId) {
    assertThat(appender.list).hasSize(1);
    ILoggingEvent event = appender.list.get(0);
    assertThat(event.getLevel()).isEqualTo(Level.WARN);
    assertThat(event.getFormattedMessage())
        .contains(messageId)
        .doesNotContain("UNDEFINED-MESSAGE");
    assertThat(event.getThrowableProxy()).isNull();
    return event.getFormattedMessage();
  }

  @Test
  @DisplayName("リクエストの検証エラー（評価項目なし）で400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnValidationError() throws Exception {
    MvcResult result = post("{\"actorEmployeeId\":\"8001\",\"items\":[]}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains("items");
  }

  @Test
  @DisplayName("本文がJSONとして読めず400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnMalformedBody() throws Exception {
    MvcResult result = post("{\"items\":");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("ドメインが入力を拒否して400を返すとき、入力不正のメッセージIDと拒否の理由を含むWARNを1件記録する")
  void shouldWarnOnDomainRejection() throws Exception {
    String reason = "Evaluation items must include categories: [COST]";
    when(defineEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException(reason));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains(reason);
  }

  @Test
  @DisplayName("プロダクトIDが数値でなく400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnNonNumericId() throws Exception {
    MvcResult result = post("abc", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("操作者がPOでなく403を返すとき、権限なしのメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnPermissionDenied() throws Exception {
    when(defineEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(
            new PriorityDecisionPermissionDeniedException(
                "Only the product owner of the product can define evaluation criteria: product 1001"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertSingleWarnWithId(PERMISSION_DENIED_ID);
  }

  @Test
  @DisplayName("評価基準が定義済みで409を返すとき、定義済みのメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnAlreadyDefined() throws Exception {
    when(defineEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Evaluation criteria already defined: product 1001"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertSingleWarnWithId(ALREADY_DEFINED_ID);
  }

  @Test
  @DisplayName("一意制約の違反が伝わり409を返すとき、定義済みのメッセージIDを含むWARNを1件記録し、DBのメッセージをログに含めない")
  void shouldWarnOnDataIntegrityViolationWithoutDbMessage() throws Exception {
    when(defineEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(
            new DataIntegrityViolationException(
                "duplicate key value violates unique constraint uk_secret_detail"));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(ALREADY_DEFINED_ID))
        .doesNotContainIgnoringCase("duplicate key")
        .doesNotContainIgnoringCase("uk_secret_detail");
  }

  @Test
  @DisplayName("定義に成功して201を返すとき、ハンドラはログを記録しない")
  void shouldNotLogOnSuccess() throws Exception {
    when(defineEvaluationCriteriaCommandService.execute(any())).thenReturn(CRITERIA_ID);
    when(evaluationCriteriaQueryService.findById(CRITERIA_ID))
        .thenReturn(Optional.of(definedCriteria()));

    MvcResult result = post(VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(appender.list).isEmpty();
  }

  // ---- 評価基準の更新（UC-PR-002）で加わる分岐 ----

  @Test
  @DisplayName("更新の対象の評価基準がなく404を返すとき、対象なしのメッセージIDと理由を含むWARNを1件記録する（UC-PR-002 前置条件）")
  void shouldWarnOnNotFound() throws Exception {
    String reason = "Evaluation criteria not found: product 1001";
    when(updateEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException(reason));

    MvcResult result = put(VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(assertSingleWarnWithId(NOT_FOUND_ID)).contains(reason);
  }

  @Test
  @DisplayName("更新で楽観ロックの競合が起き409を返すとき、同時更新のメッセージIDを含むWARNを1件記録し、定義済みのIDやORMのメッセージをログに含めない")
  void shouldWarnOnOptimisticLockConflictWithoutOrmMessage() throws Exception {
    when(updateEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(
            new OptimisticLockingFailureException(
                "Row was updated or deleted by another transaction: secret_detail"));

    MvcResult result = put(VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(UPDATE_CONFLICT_ID))
        .doesNotContain(ALREADY_DEFINED_ID)
        .doesNotContainIgnoringCase("secret_detail")
        .doesNotContainIgnoringCase("another transaction");
  }

  @Test
  @DisplayName("更新の変更理由が未入力で400を返すとき、入力不正のメッセージIDと項目名reasonを含むWARNを1件記録する")
  void shouldWarnOnMissingReason() throws Exception {
    MvcResult result = put(VALID_UPDATE_BODY.replace("\"reason\":\"コストを重視する\",", ""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains("reason");
  }

  @Test
  @DisplayName("更新の操作者がPOでなく403を返すとき、権限なしのメッセージIDを含むWARNを1件記録する")
  void shouldWarnOnUpdatePermissionDenied() throws Exception {
    when(updateEvaluationCriteriaCommandService.execute(any()))
        .thenThrow(
            new PriorityDecisionPermissionDeniedException(
                "Only the product owner of the product can update evaluation criteria: product 1001"));

    MvcResult result = put(VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertSingleWarnWithId(PERMISSION_DENIED_ID);
  }

  @Test
  @DisplayName("更新に成功して200を返すとき、ハンドラはログを記録しない")
  void shouldNotLogOnUpdateSuccess() throws Exception {
    when(updateEvaluationCriteriaCommandService.execute(any())).thenReturn(CRITERIA_ID);
    when(evaluationCriteriaQueryService.findById(CRITERIA_ID))
        .thenReturn(Optional.of(definedCriteria()));

    MvcResult result = put(VALID_UPDATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(appender.list).isEmpty();
  }

  // ---- 評価基準の参照（UC-PR-003）で加わる分岐 ----

  @Test
  @DisplayName("参照でプロダクトに評価基準がなく404を返すとき、対象なしのメッセージIDと理由を含むWARNを1件記録する（UC-PR-003 代替フロー3a）")
  void shouldWarnOnViewNotFound() throws Exception {
    String reason = "Evaluation criteria not found: product 1001";
    when(evaluationCriteriaQueryService.getByProductId(PRODUCT_ID))
        .thenThrow(new EntityNotFoundException(reason));

    MvcResult result = get(String.valueOf(PRODUCT_ID.value()));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(assertSingleWarnWithId(NOT_FOUND_ID)).contains(reason);
  }

  @Test
  @DisplayName("参照のプロダクトIDが数値でなく400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する（UC-PR-003）")
  void shouldWarnOnViewNonNumericId() throws Exception {
    MvcResult result = get("abc");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("参照に成功して200を返すとき、ハンドラはログを記録しない（UC-PR-003）")
  void shouldNotLogOnViewSuccess() throws Exception {
    when(evaluationCriteriaQueryService.getByProductId(PRODUCT_ID)).thenReturn(definedCriteria());

    MvcResult result = get(String.valueOf(PRODUCT_ID.value()));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(appender.list).isEmpty();
  }

  // ---- 価値の評価（UC-PR-004）で加わる分岐 ----
  // 価値の評価の 400・403・404 は評価基準を対象にしないため、文言に「評価基準」を含めない（docs/plans/issue-1019-plan.md D8）

  @Test
  @DisplayName("価値評価の価値スコアが範囲外で400を返すとき、入力不正のメッセージIDと項目名valueScoreを含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-004）")
  void shouldWarnOnValueScoreOutOfRange() throws Exception {
    MvcResult result =
        putValueScore(
            "{\"actorEmployeeId\":\"8001\",\"valueScore\":"
                + (PriorityScore.VALUE_SCORE_MAX + 1)
                + "}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID))
        .contains("valueScore")
        .doesNotContain("評価基準");
  }

  @Test
  @DisplayName("価値評価の要求項目IDが数値でなく400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する（UC-PR-004）")
  void shouldWarnOnValueScoreNonNumericId() throws Exception {
    MvcResult result = putValueScore("abc", VALID_VALUE_SCORE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("価値評価の操作者が所属チームのPOでなく403を返すとき、権限なしのメッセージIDを含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-004）")
  void shouldWarnOnValueScorePermissionDenied() throws Exception {
    when(evaluateValueCommandService.execute(any()))
        .thenThrow(
            new PriorityDecisionPermissionDeniedException(
                "Only the product owner of the team can evaluate value: backlog item 5001"));

    MvcResult result = putValueScore(VALID_VALUE_SCORE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(assertSingleWarnWithId(PERMISSION_DENIED_ID)).doesNotContain("評価基準");
  }

  @Test
  @DisplayName("価値評価の要求項目がなく404を返すとき、対象なしのメッセージIDと理由を含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-004 前置条件）")
  void shouldWarnOnBacklogItemNotFound() throws Exception {
    String reason = "Backlog item not found: 5001";
    when(evaluateValueCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException(reason));

    MvcResult result = putValueScore(VALID_VALUE_SCORE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(assertSingleWarnWithId(NOT_FOUND_ID)).contains(reason).doesNotContain("評価基準");
  }

  @Test
  @DisplayName("同時の価値評価と競合して409を返すとき、価値スコアの競合のメッセージIDを含むWARNを1件記録し、評価基準の409のIDや文言・原因のメッセージをログに含めない（D7）")
  void shouldWarnOnValueScoreConflict() throws Exception {
    when(evaluateValueCommandService.execute(any()))
        .thenThrow(
            new PriorityScoreConflictException(
                "Value score was evaluated by another request",
                new DataIntegrityViolationException(
                    "duplicate key value violates unique constraint uk_secret_detail")));

    MvcResult result = putValueScore(VALID_VALUE_SCORE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(VALUE_SCORE_CONFLICT_ID))
        .doesNotContain(ALREADY_DEFINED_ID)
        .doesNotContain(UPDATE_CONFLICT_ID)
        .doesNotContain("評価基準")
        .doesNotContainIgnoringCase("duplicate key")
        .doesNotContainIgnoringCase("uk_secret_detail");
  }

  @Test
  @DisplayName("価値評価に成功して200を返すとき、ハンドラはログを記録しない（UC-PR-004）")
  void shouldNotLogOnValueScoreSuccess() throws Exception {
    when(evaluateValueCommandService.execute(any()))
        .thenReturn(
            PriorityScore.evaluate(
                SCORE_ID, BACKLOG_ITEM_ID, 7, ACTOR_ID, LocalDateTime.of(2026, 12, 20, 15, 45)));

    MvcResult result = putValueScore(VALID_VALUE_SCORE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(appender.list).isEmpty();
  }

  // ---- Kano 分類（UC-PR-005）で加わる分岐 ----
  // Kano 分類の 400・403・404 は評価基準を対象にしないため、文言に「評価基準」を含めない

  @Test
  @DisplayName("Kano分類のカテゴリが未選択で400を返すとき、入力不正のメッセージIDと項目名kanoCategoryを含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-005 代替フロー3a）")
  void shouldWarnOnMissingKanoCategory() throws Exception {
    MvcResult result = putKanoCategory("{\"actorEmployeeId\":\"8001\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID))
        .contains("kanoCategory")
        .doesNotContain("評価基準");
  }

  @Test
  @DisplayName("Kano分類のカテゴリが5つのコード値以外で400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する（UC-PR-005 制約1）")
  void shouldWarnOnUnknownKanoCategory() throws Exception {
    MvcResult result =
        putKanoCategory("{\"actorEmployeeId\":\"8001\",\"kanoCategory\":\"UNKNOWN\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("Kano分類の要求項目IDが数値でなく400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する（UC-PR-005）")
  void shouldWarnOnKanoCategoryNonNumericId() throws Exception {
    MvcResult result = putKanoCategory("abc", VALID_KANO_CATEGORY_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("Kano分類の操作者が所属チームのPOでなく403を返すとき、権限なしのメッセージIDを含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-005）")
  void shouldWarnOnKanoCategoryPermissionDenied() throws Exception {
    when(classifyKanoCategoryCommandService.execute(any()))
        .thenThrow(
            new PriorityDecisionPermissionDeniedException(
                "Only the product owner of the team can classify kano category: team 2001"));

    MvcResult result = putKanoCategory(VALID_KANO_CATEGORY_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(assertSingleWarnWithId(PERMISSION_DENIED_ID)).doesNotContain("評価基準");
  }

  @Test
  @DisplayName("Kano分類の要求項目がなく404を返すとき、対象なしのメッセージIDと理由を含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-005 前置条件）")
  void shouldWarnOnKanoCategoryBacklogItemNotFound() throws Exception {
    String reason = "Backlog item not found: 5001";
    when(classifyKanoCategoryCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException(reason));

    MvcResult result = putKanoCategory(VALID_KANO_CATEGORY_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(assertSingleWarnWithId(NOT_FOUND_ID)).contains(reason).doesNotContain("評価基準");
  }

  @Test
  @DisplayName("同時のKano分類と競合して409を返すとき、Kano分類の競合のメッセージIDを含むWARNを1件記録し、評価基準・価値スコアの409のIDや文言・原因のメッセージをログに含めない（docs/plans/issue-1020-plan.md D7）")
  void shouldWarnOnKanoClassificationConflict() throws Exception {
    when(classifyKanoCategoryCommandService.execute(any()))
        .thenThrow(
            new KanoClassificationConflictException(
                "Kano category was classified by another request",
                new DataIntegrityViolationException(
                    "duplicate key value violates unique constraint uk_secret_detail")));

    MvcResult result = putKanoCategory(VALID_KANO_CATEGORY_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(KANO_CLASSIFICATION_CONFLICT_ID))
        .doesNotContain(ALREADY_DEFINED_ID)
        .doesNotContain(UPDATE_CONFLICT_ID)
        .doesNotContain(VALUE_SCORE_CONFLICT_ID)
        .doesNotContain("評価基準")
        .doesNotContain("価値スコア")
        .doesNotContainIgnoringCase("duplicate key")
        .doesNotContainIgnoringCase("uk_secret_detail");
  }

  @Test
  @DisplayName("Kano分類に成功して200を返すとき、ハンドラはログを記録しない（UC-PR-005）")
  void shouldNotLogOnKanoCategorySuccess() throws Exception {
    KanoClassificationResult classified =
        KanoClassificationResult.classify(
            KANO_RESULT_ID,
            BACKLOG_ITEM_ID,
            KanoCategory.ATTRACTIVE,
            ACTOR_ID,
            LocalDateTime.of(2026, 12, 20, 15, 45));
    when(classifyKanoCategoryCommandService.execute(any())).thenReturn(classified);

    MvcResult result = putKanoCategory(VALID_KANO_CATEGORY_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(appender.list).isEmpty();
  }

  // ---- リスク評価（UC-PR-006）で加わる分岐 ----
  // リスク評価の 400・403・404 は評価基準を対象にしないため、文言に「評価基準」を含めない

  @Test
  @DisplayName("リスク評価のリスクレベルが未設定で400を返すとき、入力不正のメッセージIDと項目名riskLevelを含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-006 代替フロー4a）")
  void shouldWarnOnMissingRiskLevel() throws Exception {
    MvcResult result = putRiskAssessment("{\"actorEmployeeId\":\"8001\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID))
        .contains("riskLevel")
        .doesNotContain("評価基準");
  }

  @Test
  @DisplayName("リスク評価のリスクレベルが3つのコード値以外で400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する（UC-PR-006 制約1）")
  void shouldWarnOnUnknownRiskLevel() throws Exception {
    MvcResult result =
        putRiskAssessment("{\"actorEmployeeId\":\"8001\",\"riskLevel\":\"UNKNOWN\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("リスク評価の発生確率が範囲外で400を返すとき、入力不正のメッセージIDと項目名probabilityを含むWARNを1件記録する（INF-PR-04 0〜1）")
  void shouldWarnOnProbabilityOutOfRange() throws Exception {
    String aboveMax =
        new BigDecimal(RiskAssessment.PROBABILITY_MAX)
            .add(BigDecimal.ONE.movePointLeft(RiskAssessment.FRACTION_DIGITS))
            .toPlainString();

    MvcResult result =
        putRiskAssessment(
            "{\"actorEmployeeId\":\"8001\",\"riskLevel\":\"HIGH\",\"probability\":"
                + aboveMax
                + "}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains("probability");
  }

  @Test
  @DisplayName("リスク評価の要求項目IDが数値でなく400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する（UC-PR-006）")
  void shouldWarnOnRiskAssessmentNonNumericId() throws Exception {
    MvcResult result = putRiskAssessment("abc", VALID_RISK_ASSESSMENT_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("リスク評価の操作者が所属チームのPOでも開発者でもなく403を返すとき、権限なしのメッセージIDを含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-006）")
  void shouldWarnOnRiskAssessmentPermissionDenied() throws Exception {
    when(evaluateRiskCommandService.execute(any()))
        .thenThrow(
            new PriorityDecisionPermissionDeniedException(
                "Only the product owner or a developer of the team can evaluate risk: team 2001"));

    MvcResult result = putRiskAssessment(VALID_RISK_ASSESSMENT_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(assertSingleWarnWithId(PERMISSION_DENIED_ID)).doesNotContain("評価基準");
  }

  @Test
  @DisplayName("リスク評価の要求項目がなく404を返すとき、対象なしのメッセージIDと理由を含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-006 前置条件）")
  void shouldWarnOnRiskAssessmentBacklogItemNotFound() throws Exception {
    String reason = "Backlog item not found: 5001";
    when(evaluateRiskCommandService.execute(any())).thenThrow(new EntityNotFoundException(reason));

    MvcResult result = putRiskAssessment(VALID_RISK_ASSESSMENT_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(assertSingleWarnWithId(NOT_FOUND_ID)).contains(reason).doesNotContain("評価基準");
  }

  @Test
  @DisplayName("同時のリスク評価と競合して409を返すとき、リスク評価の競合のメッセージIDを含むWARNを1件記録し、評価基準・価値スコア・Kano分類の409のIDや文言・原因のメッセージをログに含めない（docs/plans/issue-1021-plan.md）")
  void shouldWarnOnRiskAssessmentConflict() throws Exception {
    when(evaluateRiskCommandService.execute(any()))
        .thenThrow(
            new RiskAssessmentConflictException(
                "Risk of the backlog item was evaluated by another request",
                new DataIntegrityViolationException(
                    "duplicate key value violates unique constraint uk_secret_detail")));

    MvcResult result = putRiskAssessment(VALID_RISK_ASSESSMENT_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(RISK_ASSESSMENT_CONFLICT_ID))
        .doesNotContain(ALREADY_DEFINED_ID)
        .doesNotContain(UPDATE_CONFLICT_ID)
        .doesNotContain(VALUE_SCORE_CONFLICT_ID)
        .doesNotContain(KANO_CLASSIFICATION_CONFLICT_ID)
        .doesNotContain("評価基準")
        .doesNotContain("価値スコア")
        .doesNotContain("Kano")
        .doesNotContainIgnoringCase("duplicate key")
        .doesNotContainIgnoringCase("uk_secret_detail");
  }

  @Test
  @DisplayName("リスク評価に成功して200を返すとき、ハンドラはログを記録しない（UC-PR-006）")
  void shouldNotLogOnRiskAssessmentSuccess() throws Exception {
    RiskAssessment evaluated =
        RiskAssessment.evaluate(
            RISK_ASSESSMENT_ID,
            BACKLOG_ITEM_ID,
            RiskLevel.HIGH,
            new BigDecimal("0.30"),
            new BigDecimal("7.50"),
            ACTOR_ID,
            LocalDateTime.of(2026, 12, 20, 15, 45));
    when(evaluateRiskCommandService.execute(any())).thenReturn(evaluated);

    MvcResult result = putRiskAssessment(VALID_RISK_ASSESSMENT_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(appender.list).isEmpty();
  }

  // ---- コスト見積り（UC-PR-007）で加わる分岐 ----
  // コスト見積りの 400・403・404 は評価基準を対象にしないため、文言に「評価基準」を含めない

  @Test
  @DisplayName("コスト見積りの実装コストが未入力で400を返すとき、入力不正のメッセージIDと項目名implementationCostを含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-007 代替フロー3a）")
  void shouldWarnOnMissingImplementationCost() throws Exception {
    MvcResult result =
        putCostEstimate("{\"actorEmployeeId\":\"8001\",\"costUnit\":\"STORY_POINT\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID))
        .contains("implementationCost")
        .doesNotContain("評価基準");
  }

  @Test
  @DisplayName("コスト見積りの単位が2つのコード値以外で400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する（UC-PR-007 制約1）")
  void shouldWarnOnUnknownCostUnit() throws Exception {
    MvcResult result =
        putCostEstimate(
            "{\"actorEmployeeId\":\"8001\",\"implementationCost\":5,\"costUnit\":\"UNKNOWN\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("コスト見積りの維持コストが下限より小さく400を返すとき、入力不正のメッセージIDと項目名maintenanceCostを含むWARNを1件記録する（INF-PR-05 Integer、1以上）")
  void shouldWarnOnMaintenanceCostBelowMin() throws Exception {
    MvcResult result =
        putCostEstimate(
            "{\"actorEmployeeId\":\"8001\",\"implementationCost\":5,\"maintenanceCost\":"
                + (CostEstimate.COST_MIN - 1)
                + ",\"costUnit\":\"STORY_POINT\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(assertSingleWarnWithId(INVALID_INPUT_ID)).contains("maintenanceCost");
  }

  @Test
  @DisplayName("コスト見積りの要求項目IDが数値でなく400を返すとき、入力不正のメッセージIDを含むWARNを1件記録する（UC-PR-007）")
  void shouldWarnOnCostEstimateNonNumericId() throws Exception {
    MvcResult result = putCostEstimate("abc", VALID_COST_ESTIMATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertSingleWarnWithId(INVALID_INPUT_ID);
  }

  @Test
  @DisplayName("コスト見積りの操作者が所属チームの開発者でなく403を返すとき、権限なしのメッセージIDを含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-007 ACT-04）")
  void shouldWarnOnCostEstimatePermissionDenied() throws Exception {
    when(estimateCostCommandService.execute(any()))
        .thenThrow(
            new PriorityDecisionPermissionDeniedException(
                "Only a developer of the team can estimate cost: team 2001"));

    MvcResult result = putCostEstimate(VALID_COST_ESTIMATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(403);
    assertThat(assertSingleWarnWithId(PERMISSION_DENIED_ID)).doesNotContain("評価基準");
  }

  @Test
  @DisplayName("コスト見積りの要求項目がなく404を返すとき、対象なしのメッセージIDと理由を含み、評価基準の文言を含まないWARNを1件記録する（UC-PR-007 前置条件）")
  void shouldWarnOnCostEstimateBacklogItemNotFound() throws Exception {
    String reason = "Backlog item not found: 5001";
    when(estimateCostCommandService.execute(any())).thenThrow(new EntityNotFoundException(reason));

    MvcResult result = putCostEstimate(VALID_COST_ESTIMATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(assertSingleWarnWithId(NOT_FOUND_ID)).contains(reason).doesNotContain("評価基準");
  }

  @Test
  @DisplayName("同時のコスト見積りと競合して409を返すとき、コスト見積りの競合のメッセージID（2009）を含むWARNを1件記録し、評価基準・価値スコア・Kano分類・リスク評価の409のIDや文言・原因のメッセージをログに含めない（docs/plans/issue-1022-plan.md）")
  void shouldWarnOnCostEstimateConflict() throws Exception {
    when(estimateCostCommandService.execute(any()))
        .thenThrow(
            new CostEstimateConflictException(
                "Cost of the backlog item was estimated by another request",
                new DataIntegrityViolationException(
                    "duplicate key value violates unique constraint uk_secret_detail")));

    MvcResult result = putCostEstimate(VALID_COST_ESTIMATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(assertSingleWarnWithId(COST_ESTIMATE_CONFLICT_ID))
        .doesNotContain(ALREADY_DEFINED_ID)
        .doesNotContain(UPDATE_CONFLICT_ID)
        .doesNotContain(VALUE_SCORE_CONFLICT_ID)
        .doesNotContain(KANO_CLASSIFICATION_CONFLICT_ID)
        .doesNotContain(RISK_ASSESSMENT_CONFLICT_ID)
        .doesNotContain("評価基準")
        .doesNotContain("価値スコア")
        .doesNotContain("Kano")
        .doesNotContain("リスク")
        .doesNotContainIgnoringCase("duplicate key")
        .doesNotContainIgnoringCase("uk_secret_detail");
  }

  @Test
  @DisplayName("コスト見積りに成功して200を返すとき、ハンドラはログを記録しない（UC-PR-007）")
  void shouldNotLogOnCostEstimateSuccess() throws Exception {
    CostEstimate estimated =
        CostEstimate.estimate(
            COST_ESTIMATE_ID,
            BACKLOG_ITEM_ID,
            5,
            3,
            CostUnit.STORY_POINT,
            ACTOR_ID,
            LocalDateTime.of(2026, 12, 20, 15, 45));
    when(estimateCostCommandService.execute(any())).thenReturn(estimated);

    MvcResult result = putCostEstimate(VALID_COST_ESTIMATE_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(appender.list).isEmpty();
  }

  private static EvaluationCriteria definedCriteria() {
    return EvaluationCriteria.define(
        CRITERIA_ID,
        PRODUCT_ID,
        List.of(
            EvaluationCriterionItem.define(
                SnowflakeId.of(9201L), EvaluationCategory.VALUE, "顧客価値", new BigDecimal("40")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9202L), EvaluationCategory.KANO, "Kano分類", new BigDecimal("20")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9203L), EvaluationCategory.RISK, "技術リスク", new BigDecimal("25")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9204L), EvaluationCategory.COST, "開発コスト", new BigDecimal("15"))),
        null,
        ACTOR_ID,
        LocalDateTime.of(2026, 12, 16, 10, 30));
  }
}
