package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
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
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リスク評価 API（PUT /api/v1/backlog-items/{backlogItemId}/risk-assessment）のテスト（UC-PR-006 リスクを評価する）。
 *
 * <p>例外の変換は PriorityDecisionExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。リスクレベルの必須（代替フロー4a）と 3 つのコード値であること（制約1）、発生確率
 * （0〜1）・影響度（1〜10）の範囲と小数の桁数、操作者の必須はリクエストで検証し、サービスを呼ばない（docs/plans/issue-1021-plan.md
 * M3・M4）。範囲と桁数は RiskAssessment の定数から入力を作り、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RiskAssessmentCommandControllerのリスク評価APIのテスト（UC-PR-006）")
class RiskAssessmentCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId ASSESSMENT_ID = SnowflakeId.of(9601L);
  private static final LocalDateTime EVALUATED_AT =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 123_456_000);

  /** 最小の刻み（小数 FRACTION_DIGITS 桁の 1）。 */
  private static final BigDecimal STEP = BigDecimal.ONE.movePointLeft(RiskAssessment.FRACTION_DIGITS);

  @Mock private EvaluateRiskCommandService evaluateRiskCommandService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new RiskAssessmentCommandController(evaluateRiskCommandService))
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
    fields.put("riskLevel", quoted("HIGH"));
    fields.put("probability", "0.30");
    fields.put("impact", "7.5");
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
    return body(fields);
  }

  private static String body(Map<String, String> fields) {
    return fields.entrySet().stream()
        .map(e -> quoted(e.getKey()) + ":" + e.getValue())
        .collect(Collectors.joining(",", "{", "}"));
  }

  private static String validBody() {
    return bodyWith("riskLevel", quoted("HIGH"));
  }

  private MvcResult put(String backlogItemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/backlog-items/" + backlogItemId + "/risk-assessment")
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

  /** サービスが保存した評価結果を返す状態にする。 */
  private void givenEvaluated(
      RiskLevel riskLevel, @Nullable BigDecimal probability, @Nullable BigDecimal impact) {
    RiskAssessment evaluated =
        RiskAssessment.evaluate(
            ASSESSMENT_ID, BACKLOG_ITEM_ID, riskLevel, probability, impact, ACTOR_ID, EVALUATED_AT);
    when(evaluateRiskCommandService.execute(any())).thenReturn(evaluated);
  }

  private void givenEvaluated() {
    givenEvaluated(RiskLevel.HIGH, new BigDecimal("0.30"), new BigDecimal("7.50"));
  }

  private EvaluateRiskCommand executedCommand() {
    ArgumentCaptor<EvaluateRiskCommand> captor = ArgumentCaptor.forClass(EvaluateRiskCommand.class);
    verify(evaluateRiskCommandService).execute(captor.capture());
    return captor.getValue();
  }

  private static BigDecimal decimalAt(String json, String path) {
    Number value = JsonPath.read(json, path);
    return new BigDecimal(value.toString());
  }

  @Nested
  @DisplayName("評価できる場合（基本フロー2〜7）")
  class Success {

    @Test
    @DisplayName("評価したとき、200で保存した評価結果を返す（IDは文字列、リスクレベルはコード値、発生確率・影響度・評価者・評価日時を持つ）")
    void shouldReturnAssessment() throws Exception {
      givenEvaluated();

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9601");
      assertThat(JsonPath.<Object>read(json, "$.backlogItemId")).isEqualTo("5001");
      assertThat(JsonPath.<Object>read(json, "$.riskLevel")).isEqualTo("HIGH");
      assertThat(decimalAt(json, "$.probability")).isEqualByComparingTo("0.30");
      assertThat(decimalAt(json, "$.impact")).isEqualByComparingTo("7.50");
      assertThat(JsonPath.<Object>read(json, "$.evaluatedBy")).isEqualTo("8002");
      assertThat(JsonPath.<Object>read(json, "$.evaluatedAt"))
          .isEqualTo("2026-12-20T15:45:30.123456");
    }

    @Test
    @DisplayName("発生確率・影響度のない評価結果では、応答の発生確率・影響度はnullになる（M3）")
    void shouldReturnNullProbabilityAndImpact() throws Exception {
      givenEvaluated(RiskLevel.LOW, null, null);

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
      assertThat(body.get("probability")).isNull();
      assertThat(body.get("impact")).isNull();
    }

    @Test
    @DisplayName("評価したとき、パスの要求項目IDと本文の操作者・リスクレベル・発生確率・影響度をリスク評価コマンドへ渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenEvaluated();

      put(validBody());

      EvaluateRiskCommand command = executedCommand();
      assertThat(command.backlogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.riskLevel()).isEqualTo(RiskLevel.HIGH);
      assertThat(command.probability()).isEqualByComparingTo("0.30");
      assertThat(command.impact()).isEqualByComparingTo("7.5");
    }

    @Test
    @DisplayName("3つのリスクレベルのコード値のどれでも200で評価でき、そのレベルがコマンドへ渡る（UC-PR-006 制約1）")
    void shouldAcceptAllRiskLevels() throws Exception {
      for (RiskLevel level : RiskLevel.values()) {
        reset(evaluateRiskCommandService);
        givenEvaluated(level, null, null);

        MvcResult result = put(bodyWith("riskLevel", quoted(level.name())));

        assertThat(result.getResponse().getStatus()).as("level %s", level).isEqualTo(200);
        assertThat(executedCommand().riskLevel()).isEqualTo(level);
      }
    }

    @Test
    @DisplayName("発生確率・影響度を省略・nullにしても200で評価でき、コマンドにはnullが渡る（必須はリスクレベルだけ、M3）")
    void shouldAcceptMissingProbabilityAndImpact() throws Exception {
      for (String token : Arrays.asList(null, "null")) {
        reset(evaluateRiskCommandService);
        givenEvaluated(RiskLevel.MEDIUM, null, null);
        Map<String, String> fields = validFields();
        if (token == null) {
          fields.remove("probability");
          fields.remove("impact");
        } else {
          fields.put("probability", token);
          fields.put("impact", token);
        }

        MvcResult result = put(body(fields));

        assertThat(result.getResponse().getStatus()).as("token %s", token).isEqualTo(200);
        EvaluateRiskCommand command = executedCommand();
        assertThat(command.probability()).isNull();
        assertThat(command.impact()).isNull();
      }
    }

    @Test
    @DisplayName("発生確率の下限・上限と影響度の下限・上限は200で受け付ける（INF-PR-04 0〜1・1〜10、境界値）")
    void shouldAcceptBoundaries() throws Exception {
      List<List<String>> boundaries =
          List.of(
              List.of(RiskAssessment.PROBABILITY_MIN, RiskAssessment.IMPACT_MIN),
              List.of(RiskAssessment.PROBABILITY_MAX, RiskAssessment.IMPACT_MAX));
      for (List<String> pair : boundaries) {
        reset(evaluateRiskCommandService);
        givenEvaluated();
        Map<String, String> fields = validFields();
        fields.put("probability", pair.get(0));
        fields.put("impact", pair.get(1));

        MvcResult result = put(body(fields));

        assertThat(result.getResponse().getStatus()).as("boundary %s", pair).isEqualTo(200);
        EvaluateRiskCommand command = executedCommand();
        assertThat(command.probability()).isEqualByComparingTo(pair.get(0));
        assertThat(command.impact()).isEqualByComparingTo(pair.get(1));
      }
    }
  }

  @Nested
  @DisplayName("リクエストの入力不正は400（RFC 9457）で、サービスを呼ばない")
  class BadRequest {

    @Test
    @DisplayName("リスクレベルを省略・nullにしたとき、400でriskLevelを返す（代替フロー4a リスクレベルが未設定）")
    void shouldRejectMissingRiskLevel() throws Exception {
      MvcResult missing = put(bodyWith("riskLevel", null));
      MvcResult nullValue = put(bodyWith("riskLevel", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("riskLevel");
      assertProblem(nullValue, 400);
      assertThat(detail(nullValue)).contains("riskLevel");
      verifyNoInteractions(evaluateRiskCommandService);
    }

    @Test
    @DisplayName("リスクレベルが3つのコード値以外（未知のコード・空文字・日本語ラベル）のとき、400となる（制約1）")
    void shouldRejectUnknownRiskLevel() throws Exception {
      for (String token : List.of(quoted("UNKNOWN"), quoted(""), quoted("高"))) {
        MvcResult result = put(bodyWith("riskLevel", token));

        assertProblem(result, 400);
      }
      verifyNoInteractions(evaluateRiskCommandService);
    }

    @Test
    @DisplayName("発生確率が下限より小さい・上限より大きい・小数の桁数を超えるとき、400でprobabilityを返す（INF-PR-04 0〜1、M4）")
    void shouldRejectInvalidProbability() throws Exception {
      List<String> tokens =
          List.of(
              new BigDecimal(RiskAssessment.PROBABILITY_MIN).subtract(STEP).toPlainString(),
              new BigDecimal(RiskAssessment.PROBABILITY_MAX).add(STEP).toPlainString(),
              new BigDecimal("0.30").add(STEP.movePointLeft(1)).toPlainString());
      for (String token : tokens) {
        MvcResult result = put(bodyWith("probability", token));

        assertProblem(result, 400);
        assertThat(detail(result)).as("probability %s", token).contains("probability");
      }
      verifyNoInteractions(evaluateRiskCommandService);
    }

    @Test
    @DisplayName("影響度が下限より小さい・上限より大きい・小数の桁数を超えるとき、400でimpactを返す（INF-PR-04 1〜10、M4）")
    void shouldRejectInvalidImpact() throws Exception {
      List<String> tokens =
          List.of(
              new BigDecimal(RiskAssessment.IMPACT_MIN).subtract(STEP).toPlainString(),
              new BigDecimal(RiskAssessment.IMPACT_MAX).add(STEP).toPlainString(),
              new BigDecimal("5.50").add(STEP.movePointLeft(1)).toPlainString());
      for (String token : tokens) {
        MvcResult result = put(bodyWith("impact", token));

        assertProblem(result, 400);
        assertThat(detail(result)).as("impact %s", token).contains("impact");
      }
      verifyNoInteractions(evaluateRiskCommandService);
    }

    @Test
    @DisplayName("発生確率・影響度が数値として読めないとき、400となる")
    void shouldRejectNonNumericProbabilityAndImpact() throws Exception {
      MvcResult probability = put(bodyWith("probability", quoted("たかい")));
      MvcResult impact = put(bodyWith("impact", quoted("おおきい")));

      assertProblem(probability, 400);
      assertProblem(impact, 400);
      verifyNoInteractions(evaluateRiskCommandService);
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
      verifyNoInteractions(evaluateRiskCommandService);
    }

    @Test
    @DisplayName("要求項目ID・操作者IDが数値でないとき、400となる（spec「数値でないIDは400」）")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult backlogItemId = put("abc", validBody());
      MvcResult actorId = put(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(backlogItemId, 400);
      assertProblem(actorId, 400);
      verifyNoInteractions(evaluateRiskCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = put("{\"riskLevel\":");

      assertProblem(result, 400);
      verifyNoInteractions(evaluateRiskCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("操作者が所属チームのPOでも開発者でもないとき、403となる（ACT-02・ACT-04）")
    void shouldReturnForbidden() throws Exception {
      when(evaluateRiskCommandService.execute(any()))
          .thenThrow(
              new PriorityDecisionPermissionDeniedException(
                  "Only the product owner or a developer of the team can evaluate risk: team 2001"));

      assertProblem(put(validBody()), 403);
    }

    @Test
    @DisplayName("要求項目が存在しないとき（EntityNotFoundException）、404となり、サービスのメッセージをdetailに返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      String message = "Backlog item not found: 5001";
      when(evaluateRiskCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("同時の評価と競合したとき（RiskAssessmentConflictException）、409となり、原因のメッセージや他の操作（評価基準・価値スコア・Kano分類）の文言をdetailに含めない")
    void shouldReturnConflict() throws Exception {
      when(evaluateRiskCommandService.execute(any()))
          .thenThrow(
              new RiskAssessmentConflictException(
                  "Risk of the backlog item was evaluated by another request",
                  new OptimisticLockingFailureException(
                      "Row was updated or deleted by another transaction: secret_detail")));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
      assertThat(detail(result))
          .doesNotContainIgnoringCase("secret_detail")
          .doesNotContainIgnoringCase("another transaction")
          .doesNotContainIgnoringCase("evaluation criteria")
          .doesNotContainIgnoringCase("value score")
          .doesNotContainIgnoringCase("kano");
    }

    @Test
    @DisplayName("403・404・409のエラー応答はProblem Detailsのtitle・status・detailを持ち、スタックトレースを含めない（RFC 9457）")
    void shouldReturnProblemWithoutStackTrace() throws Exception {
      when(evaluateRiskCommandService.execute(any()))
          .thenThrow(new PriorityDecisionPermissionDeniedException("denied"))
          .thenThrow(new EntityNotFoundException("Backlog item not found: 5001"))
          .thenThrow(
              new RiskAssessmentConflictException(
                  "Risk of the backlog item was evaluated by another request",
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
