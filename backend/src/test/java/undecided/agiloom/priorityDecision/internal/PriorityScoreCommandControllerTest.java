package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 価値評価API（PUT /api/v1/backlog-items/{backlogItemId}/value-score）のテスト（UC-PR-004 価値を評価する）。
 *
 * <p>例外の変換は PriorityDecisionExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。価値スコアの必須・範囲・整数であること（小数を丸めない）と操作者の必須はリクエストで
 * 検証し、サービスを呼ばない（docs/plans/issue-1019-plan.md D1）。範囲は PriorityScore の定数を基準に組み立て、数値を直書きしない
 * （ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("PriorityScoreCommandControllerの価値評価APIのテスト（UC-PR-004）")
class PriorityScoreCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId SCORE_ID = SnowflakeId.of(9101L);
  private static final LocalDateTime EVALUATED_AT = LocalDateTime.of(2026, 12, 20, 15, 45);

  @Mock private EvaluateValueCommandService evaluateValueCommandService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new PriorityScoreCommandController(evaluateValueCommandService))
            .setControllerAdvice(new PriorityDecisionExceptionHandler())
            .build();
  }

  /** JSON の文字列値として引用符で囲む。 */
  private static String quoted(String value) {
    return "\"" + value + "\"";
  }

  /** 正しい本文の項目（値は JSON のトークン）。テストごとに項目を差し替え・削除して使う。 */
  private static Map<String, String> validFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("actorEmployeeId", quoted(String.valueOf(ACTOR_ID.value())));
    fields.put("valueScore", "7");
    return fields;
  }

  /** 本文の 1 つの項目を差し替えた本文。token が null ならその項目を本文に含めない。 */
  private static String bodyWith(String field, @Nullable String token) {
    Map<String, String> fields = validFields();
    if (token == null) {
      fields.remove(field);
    } else {
      fields.put(field, token);
    }
    return fields.entrySet().stream()
        .map(e -> quoted(e.getKey()) + ":" + e.getValue())
        .collect(Collectors.joining(",", "{", "}"));
  }

  private static String validBody() {
    return bodyWith("valueScore", "7");
  }

  private MvcResult put(String backlogItemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/backlog-items/" + backlogItemId + "/value-score")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String body) throws Exception {
    return put(String.valueOf(BACKLOG_ITEM_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  /** サービスが保存したスコア（価値スコアは指定した値）を返す状態にする。 */
  private void givenEvaluated(int valueScore) {
    when(evaluateValueCommandService.execute(any()))
        .thenReturn(
            PriorityScore.evaluate(SCORE_ID, BACKLOG_ITEM_ID, valueScore, ACTOR_ID, EVALUATED_AT));
  }

  private EvaluateValueCommand executedCommand() {
    ArgumentCaptor<EvaluateValueCommand> captor =
        ArgumentCaptor.forClass(EvaluateValueCommand.class);
    verify(evaluateValueCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("評価できる場合（基本フロー3〜5）")
  class Success {

    @Test
    @DisplayName("評価したとき、200で保存したスコアを返す（IDは文字列、価値スコアは数値、状態は評価中のコード値、評価者・評価日時を持つ、D1）")
    void shouldReturnEvaluatedScore() throws Exception {
      givenEvaluated(7);

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
      assertThat(JsonPath.<Object>read(json, "$.backlogItemId")).isEqualTo("5001");
      assertThat(JsonPath.<Object>read(json, "$.valueScore")).isEqualTo(7);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("EVALUATING");
      assertThat(JsonPath.<Object>read(json, "$.evaluatedBy")).isEqualTo("8002");
      assertThat(JsonPath.<Object>read(json, "$.evaluatedAt")).isEqualTo("2026-12-20T15:45:00");
    }

    @Test
    @DisplayName("評価したとき、パスの要求項目IDと本文の操作者・価値スコアを評価コマンドへ渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenEvaluated(7);

      put(validBody());

      EvaluateValueCommand command = executedCommand();
      assertThat(command.backlogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.valueScore()).isEqualTo(7);
    }

    @Test
    @DisplayName("価値スコアが下限（VALUE_SCORE_MIN）ちょうどのとき、200で評価でき、その値がコマンドへ渡る（境界値）")
    void shouldAcceptMin() throws Exception {
      givenEvaluated(PriorityScore.VALUE_SCORE_MIN);

      MvcResult result = put(bodyWith("valueScore", String.valueOf(PriorityScore.VALUE_SCORE_MIN)));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().valueScore()).isEqualTo(PriorityScore.VALUE_SCORE_MIN);
    }

    @Test
    @DisplayName("価値スコアが上限（VALUE_SCORE_MAX）ちょうどのとき、200で評価でき、その値がコマンドへ渡る（境界値）")
    void shouldAcceptMax() throws Exception {
      givenEvaluated(PriorityScore.VALUE_SCORE_MAX);

      MvcResult result = put(bodyWith("valueScore", String.valueOf(PriorityScore.VALUE_SCORE_MAX)));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().valueScore()).isEqualTo(PriorityScore.VALUE_SCORE_MAX);
    }
  }

  @Nested
  @DisplayName("リクエストの入力不正は400（RFC 9457）で、サービスを呼ばない")
  class BadRequest {

    @Test
    @DisplayName("価値スコアが下限より1小さい・上限より1大きいとき、400でvalueScoreを返す（制約1、代替フロー3a）")
    void shouldRejectOutOfRange() throws Exception {
      for (int score :
          List.of(PriorityScore.VALUE_SCORE_MIN - 1, PriorityScore.VALUE_SCORE_MAX + 1)) {
        MvcResult result = put(bodyWith("valueScore", String.valueOf(score)));

        assertProblem(result, 400);
        assertThat(detail(result)).as("valueScore %d", score).contains("valueScore");
      }
      verifyNoInteractions(evaluateValueCommandService);
    }

    @Test
    @DisplayName("価値スコアが小数（5.5）のとき、整数に丸めずに400でvalueScoreを返す（INF-PR-02 Integer、D1）")
    void shouldRejectFraction() throws Exception {
      MvcResult result = put(bodyWith("valueScore", "5.5"));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("valueScore");
      verifyNoInteractions(evaluateValueCommandService);
    }

    @Test
    @DisplayName("価値スコアを省略・nullにしたとき、400でvalueScoreを返す（基本フロー3 スコアの入力）")
    void shouldRejectMissingValueScore() throws Exception {
      MvcResult missing = put(bodyWith("valueScore", null));
      MvcResult nullValue = put(bodyWith("valueScore", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("valueScore");
      assertProblem(nullValue, 400);
      assertThat(detail(nullValue)).contains("valueScore");
      verifyNoInteractions(evaluateValueCommandService);
    }

    @Test
    @DisplayName("価値スコアが数値として読めない文字列のとき、400となる")
    void shouldRejectNonNumericValueScore() throws Exception {
      MvcResult result = put(bodyWith("valueScore", quoted("高い")));

      assertProblem(result, 400);
      verifyNoInteractions(evaluateValueCommandService);
    }

    @Test
    @DisplayName("操作者IDを省略・空白にしたとき、400でactorEmployeeIdを返す")
    void shouldRejectMissingActor() throws Exception {
      MvcResult missing = put(bodyWith("actorEmployeeId", null));
      MvcResult blank = put(bodyWith("actorEmployeeId", quoted(" ")));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("actorEmployeeId");
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains("actorEmployeeId");
      verifyNoInteractions(evaluateValueCommandService);
    }

    @Test
    @DisplayName("要求項目ID・操作者IDが数値でないとき、400となる（spec「数値でないIDは400」）")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult backlogItemId = put("abc", validBody());
      MvcResult actorId = put(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(backlogItemId, 400);
      assertProblem(actorId, 400);
      verifyNoInteractions(evaluateValueCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = put("{\"valueScore\":");

      assertProblem(result, 400);
      verifyNoInteractions(evaluateValueCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("操作者が所属チームのPOでないとき、403となる（ACT-02）")
    void shouldReturnForbidden() throws Exception {
      when(evaluateValueCommandService.execute(any()))
          .thenThrow(
              new PriorityDecisionPermissionDeniedException(
                  "Only the product owner of the team can evaluate value: backlog item 5001"));

      assertProblem(put(validBody()), 403);
    }

    @Test
    @DisplayName("要求項目が存在しないとき（EntityNotFoundException）、404となり、サービスのメッセージをdetailに返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      String message = "Backlog item not found: 5001";
      when(evaluateValueCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("同時の評価と競合したとき（PriorityScoreConflictException）、409となり、原因のメッセージや評価基準の文言をdetailに含めない（D7）")
    void shouldReturnConflict() throws Exception {
      when(evaluateValueCommandService.execute(any()))
          .thenThrow(
              new PriorityScoreConflictException(
                  "Value score was evaluated by another request",
                  new OptimisticLockingFailureException(
                      "Row was updated or deleted by another transaction: secret_detail")));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
      assertThat(detail(result))
          .doesNotContainIgnoringCase("secret_detail")
          .doesNotContainIgnoringCase("another transaction")
          .doesNotContainIgnoringCase("evaluation criteria");
    }

    @Test
    @DisplayName("ドメインが価値スコアの範囲で拒否したとき（IllegalArgumentException）、400となりメッセージをdetailに返す")
    void shouldReturnBadRequestForDomainRejection() throws Exception {
      String message = "Value score must be between 1 and 10 but was 11";
      when(evaluateValueCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 400);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("403・404・409のエラー応答はProblem Detailsのtitle・status・detailを持ち、スタックトレースを含めない（RFC 9457）")
    void shouldReturnProblemWithoutStackTrace() throws Exception {
      when(evaluateValueCommandService.execute(any()))
          .thenThrow(new PriorityDecisionPermissionDeniedException("denied"))
          .thenThrow(new EntityNotFoundException("Backlog item not found: 5001"))
          .thenThrow(
              new PriorityScoreConflictException(
                  "Value score was evaluated by another request",
                  new OptimisticLockingFailureException("conflict")));

      for (MvcResult result : List.of(put(validBody()), put(validBody()), put(validBody()))) {
        String json = result.getResponse().getContentAsString();
        Map<String, Object> body = JsonPath.read(json, "$");
        assertThat(body).containsKeys("title", "status", "detail");
        assertThat(body).doesNotContainKeys("trace", "stackTrace", "exception");
        assertThat(json).doesNotContain("at undecided.").doesNotContain("java.lang.");
      }
    }
  }
}
