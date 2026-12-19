package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位計算 API（POST /api/v1/scrum-teams/{scrumTeamId}/priority-calculations）のテスト（UC-PR-008 優先順位を計算する）。
 *
 * <p>例外の変換は PriorityDecisionExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることと、メッセージID付きの WARN を 1 件記録することを確かめる。ハンドラーの assignableTypes に
 * このコントローラーがないと、変換されずこのテストが失敗する。評価が未完了の項目があるとき（代替フロー3a）は 409（w.ag.pr.2010）で、
 * 拡張プロパティ unevaluatedItems に未評価の要求項目と欠けているカテゴリを返す（docs/plans/issue-1023-plan.md D8）。保存時の同時
 * 更新の競合は 409（w.ag.pr.2011）で、既存の 409（2003、2005〜2009）と区別する（D9）。ID は文字列で返す。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("PriorityCalculationCommandControllerの優先順位計算APIのテスト（UC-PR-008）")
class PriorityCalculationCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId EVALUATOR_ID = SnowflakeId.of(8005L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9100L);
  private static final SnowflakeId SCORE_A_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId SCORE_B_ID = SnowflakeId.of(9502L);
  private static final SnowflakeId ITEM_A = SnowflakeId.of(5001L);
  private static final SnowflakeId ITEM_B = SnowflakeId.of(5002L);
  private static final SnowflakeId ITEM_C = SnowflakeId.of(5003L);
  private static final LocalDateTime EVALUATED_AT = LocalDateTime.of(2026, 12, 18, 10, 0);
  private static final LocalDateTime CALCULATED_AT =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 123_456_000);

  private static final String INVALID_INPUT_ID = "w.ag.pr.2001";
  private static final String PERMISSION_DENIED_ID = "w.ag.pr.2002";
  private static final String NOT_FOUND_ID = "w.ag.pr.2004";
  private static final String UNEVALUATED_ID = "w.ag.pr.2010";
  private static final String CALCULATION_CONFLICT_ID = "w.ag.pr.2011";

  /** 既存の 409 のメッセージID（2003、2005〜2009）。新しい 409 と取り違えていないことを確かめる。 */
  private static final List<String> OTHER_CONFLICT_IDS =
      List.of(
          "w.ag.pr.2003",
          "w.ag.pr.2005",
          "w.ag.pr.2006",
          "w.ag.pr.2007",
          "w.ag.pr.2008",
          "w.ag.pr.2009");

  @Mock private CalculatePriorityCommandService calculatePriorityCommandService;

  private MockMvc mockMvc;
  private Logger logger;
  private ListAppender<ILoggingEvent> appender;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new PriorityCalculationCommandController(calculatePriorityCommandService))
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

  private static String body(String actorEmployeeIdToken) {
    return "{\"actorEmployeeId\":" + actorEmployeeIdToken + "}";
  }

  private static String validBody() {
    return body("\"" + ACTOR_ID.value() + "\"");
  }

  private MvcResult post(String scrumTeamId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/scrum-teams/" + scrumTeamId + "/priority-calculations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(String body) throws Exception {
    return post(String.valueOf(SCRUM_TEAM_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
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

  private static PriorityScore calculatedScore(
      SnowflakeId scoreId, SnowflakeId backlogItemId, String score, int priority) {
    PriorityScore priorityScore =
        PriorityScore.evaluate(scoreId, backlogItemId, 7, EVALUATOR_ID, EVALUATED_AT);
    priorityScore.calculate(new BigDecimal(score), priority, ACTOR_ID, CALCULATED_AT);
    return priorityScore;
  }

  private void givenCalculated(List<PriorityScore> scores) {
    when(calculatePriorityCommandService.execute(any()))
        .thenReturn(
            new PriorityCalculationResult(
                SCRUM_TEAM_ID, CRITERIA_ID, ACTOR_ID, CALCULATED_AT, scores));
  }

  @Nested
  @DisplayName("計算できる場合（基本フロー2〜5）")
  class Success {

    @Test
    @DisplayName("計算したとき、200でチームID・評価基準ID・計算者・計算日時と、要求項目ごとのスコアID・要求項目ID・計算スコア・優先順位・状態を返す（IDは文字列、D15）")
    void shouldReturnCalculation() throws Exception {
      givenCalculated(
          List.of(
              calculatedScore(SCORE_A_ID, ITEM_A, "100.00", 1),
              calculatedScore(SCORE_B_ID, ITEM_B, "72.50", 2)));

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.scrumTeamId")).isEqualTo("2001");
      assertThat(JsonPath.<Object>read(json, "$.evaluationCriteriaId")).isEqualTo("9100");
      assertThat(JsonPath.<Object>read(json, "$.calculatedBy")).isEqualTo("8001");
      assertThat(JsonPath.<Object>read(json, "$.calculatedAt"))
          .isEqualTo("2026-12-20T15:45:30.123456");
      assertThat(JsonPath.<List<Object>>read(json, "$.priorityScores")).hasSize(2);
      assertThat(JsonPath.<Object>read(json, "$.priorityScores[0].id")).isEqualTo("9501");
      assertThat(JsonPath.<Object>read(json, "$.priorityScores[0].backlogItemId"))
          .isEqualTo("5001");
      assertThat(new BigDecimal(JsonPath.read(json, "$.priorityScores[0].calculatedScore").toString()))
          .isEqualByComparingTo("100.00");
      assertThat(JsonPath.<Object>read(json, "$.priorityScores[0].priority")).isEqualTo(1);
      assertThat(JsonPath.<Object>read(json, "$.priorityScores[0].status")).isEqualTo("UNDECIDED");
      assertThat(JsonPath.<Object>read(json, "$.priorityScores[1].id")).isEqualTo("9502");
      assertThat(new BigDecimal(JsonPath.read(json, "$.priorityScores[1].calculatedScore").toString()))
          .isEqualByComparingTo("72.50");
      assertThat(JsonPath.<Object>read(json, "$.priorityScores[1].priority")).isEqualTo(2);
      assertThat(appender.list).isEmpty();
    }

    @Test
    @DisplayName("計算対象がないとき、200で空の一覧を返す（D14）")
    void shouldReturnEmptyList() throws Exception {
      givenCalculated(List.of());

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$.priorityScores"))
          .isEmpty();
    }

    @Test
    @DisplayName("パスのチームIDと本文の操作者を優先順位計算コマンドへ渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenCalculated(List.of());

      post(validBody());

      ArgumentCaptor<CalculatePriorityCommand> captor =
          ArgumentCaptor.forClass(CalculatePriorityCommand.class);
      verify(calculatePriorityCommandService).execute(captor.capture());
      assertThat(captor.getValue().scrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
      assertThat(captor.getValue().actorEmployeeId()).isEqualTo(ACTOR_ID);
    }
  }

  @Nested
  @DisplayName("入力不正は400（RFC 9457、w.ag.pr.2001）で、サービスを呼ばない（C9）")
  class InvalidInput {

    @Test
    @DisplayName("チームIDが数値でないとき、400となる")
    void shouldRejectNonNumericTeamId() throws Exception {
      MvcResult result = post("abc", validBody());

      assertProblem(result, 400);
      assertSingleWarnWithId(INVALID_INPUT_ID);
      verifyNoInteractions(calculatePriorityCommandService);
    }

    @Test
    @DisplayName("操作者IDが数値でないとき、400となる")
    void shouldRejectNonNumericActorId() throws Exception {
      MvcResult result = post(body("\"abc\""));

      assertProblem(result, 400);
      assertSingleWarnWithId(INVALID_INPUT_ID);
      verifyNoInteractions(calculatePriorityCommandService);
    }

    @Test
    @DisplayName("操作者IDが省略・null・空白のとき、400でactorEmployeeIdを返す")
    void shouldRejectMissingActorId() throws Exception {
      for (String requestBody : List.of("{}", body("null"), body("\"  \""))) {
        appender.list.clear();

        MvcResult result = post(requestBody);

        assertProblem(result, 400);
        assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
            .contains("actorEmployeeId");
        assertSingleWarnWithId(INVALID_INPUT_ID);
      }
      verifyNoInteractions(calculatePriorityCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post("{");

      assertProblem(result, 400);
      assertSingleWarnWithId(INVALID_INPUT_ID);
      verifyNoInteractions(calculatePriorityCommandService);
    }
  }

  @Nested
  @DisplayName("サービスの拒否の変換（RFC 9457、メッセージID付きWARN）")
  class Rejection {

    @Test
    @DisplayName("チームまたは評価基準がなく404を返すとき、detailにサービスのメッセージを返し、対象なしのメッセージIDのWARNを1件記録する（C3・C9）")
    void shouldReturn404() throws Exception {
      String reason = "Evaluation criteria not found: product 1001";
      when(calculatePriorityCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException(reason));

      MvcResult result = post(validBody());

      assertProblem(result, 404);
      assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
          .isEqualTo(reason);
      assertThat(assertSingleWarnWithId(NOT_FOUND_ID)).contains(reason);
    }

    @Test
    @DisplayName("操作者がチームのPOでなく403を返すとき、権限なしのメッセージIDのWARNを1件記録する（C2）")
    void shouldReturn403() throws Exception {
      when(calculatePriorityCommandService.execute(any()))
          .thenThrow(
              new PriorityDecisionPermissionDeniedException(
                  "Only the product owner of the team can calculate priority: team 2001"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
      assertSingleWarnWithId(PERMISSION_DENIED_ID);
    }

    @Test
    @DisplayName("評価が未完了の項目があり409を返すとき、unevaluatedItemsに未評価の要求項目ID（文字列）と欠けているカテゴリ（コード値）を返し、2010のWARNを1件記録し、既存の409のIDを使わない（代替フロー3a、C7・D8）")
    void shouldReturn409WithUnevaluatedItems() throws Exception {
      when(calculatePriorityCommandService.execute(any()))
          .thenThrow(
              new UnevaluatedBacklogItemsException(
                  List.of(
                      new UnevaluatedBacklogItem(
                          ITEM_B, List.of(EvaluationCategory.KANO, EvaluationCategory.COST)),
                      new UnevaluatedBacklogItem(ITEM_C, List.of(EvaluationCategory.VALUE)))));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      String json = result.getResponse().getContentAsString();
      List<Map<String, Object>> items = JsonPath.read(json, "$.unevaluatedItems");
      assertThat(items).hasSize(2);
      assertThat(items.get(0).get("backlogItemId")).isEqualTo("5002");
      assertThat(items.get(0).get("missingCategories")).isEqualTo(List.of("KANO", "COST"));
      assertThat(items.get(1).get("backlogItemId")).isEqualTo("5003");
      assertThat(items.get(1).get("missingCategories")).isEqualTo(List.of("VALUE"));
      String message = assertSingleWarnWithId(UNEVALUATED_ID);
      OTHER_CONFLICT_IDS.forEach(id -> assertThat(message).doesNotContain(id));
    }

    @Test
    @DisplayName("保存時に同時更新と競合して409を返すとき、2011のWARNを1件記録し、既存の409のIDやORMのメッセージを応答とログに含めない（C10・D9）")
    void shouldReturn409OnConcurrentCalculation() throws Exception {
      when(calculatePriorityCommandService.execute(any()))
          .thenThrow(
              new PriorityCalculationConflictException(
                  "Priority scores were updated by another request",
                  new OptimisticLockingFailureException(
                      "Row was updated or deleted by another transaction: secret_detail")));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(result.getResponse().getContentAsString())
          .doesNotContainIgnoringCase("secret_detail")
          .doesNotContainIgnoringCase("another transaction");
      String message = assertSingleWarnWithId(CALCULATION_CONFLICT_ID);
      OTHER_CONFLICT_IDS.forEach(id -> assertThat(message).doesNotContain(id));
      assertThat(message)
          .doesNotContainIgnoringCase("secret_detail")
          .doesNotContainIgnoringCase("another transaction");
    }
  }
}
