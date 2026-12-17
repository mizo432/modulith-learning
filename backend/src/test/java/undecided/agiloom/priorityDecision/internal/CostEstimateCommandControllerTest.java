package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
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
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * コスト見積り API（PUT /api/v1/backlog-items/{backlogItemId}/cost-estimate）のテスト（UC-PR-007 コストを見積もる）。
 *
 * <p>例外の変換は PriorityDecisionExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。ハンドラーの assignableTypes にこのコントローラーがないと、変換されずこのテストが
 * 失敗する。実装コストの必須（代替フロー3a）、単位が 2 つのコード値であること（制約1）、実装コスト・維持コストが
 * {@link CostEstimate#COST_MIN} 以上 {@link CostEstimate#COST_MAX} 以下の整数であること（INF-PR-05 Integer）、操作者の必須は
 * リクエストで検証し、サービスを呼ばない（docs/plans/issue-1022-plan.md M3〜M5）。小数は整数に丸めずに 400 にする。範囲は
 * CostEstimate の定数から入力を作り、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("CostEstimateCommandControllerのコスト見積りAPIのテスト（UC-PR-007）")
class CostEstimateCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId COST_ID = SnowflakeId.of(9801L);
  private static final LocalDateTime ESTIMATED_AT =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 123_456_000);

  private static final List<String> COST_FIELDS = List.of("implementationCost", "maintenanceCost");

  @Mock private EstimateCostCommandService estimateCostCommandService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new CostEstimateCommandController(estimateCostCommandService))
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
    fields.put("implementationCost", "5");
    fields.put("maintenanceCost", "3");
    fields.put("costUnit", quoted("STORY_POINT"));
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
    return body(validFields());
  }

  private MvcResult put(String backlogItemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/backlog-items/" + backlogItemId + "/cost-estimate")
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

  /** サービスが保存した見積りを返す状態にする。 */
  private void givenEstimated(
      int implementationCost, @Nullable Integer maintenanceCost, CostUnit costUnit) {
    CostEstimate estimated =
        CostEstimate.estimate(
            COST_ID,
            BACKLOG_ITEM_ID,
            implementationCost,
            maintenanceCost,
            costUnit,
            ACTOR_ID,
            ESTIMATED_AT);
    when(estimateCostCommandService.execute(any())).thenReturn(estimated);
  }

  private void givenEstimated() {
    givenEstimated(5, 3, CostUnit.STORY_POINT);
  }

  private EstimateCostCommand executedCommand() {
    ArgumentCaptor<EstimateCostCommand> captor = ArgumentCaptor.forClass(EstimateCostCommand.class);
    verify(estimateCostCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("見積もれる場合（基本フロー2〜6）")
  class Success {

    @Test
    @DisplayName("見積もったとき、200で保存した見積りを返す（IDは文字列、単位はコード値、実装コスト・維持コスト・見積もり者・見積もり日時を持つ）")
    void shouldReturnEstimate() throws Exception {
      givenEstimated();

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9801");
      assertThat(JsonPath.<Object>read(json, "$.backlogItemId")).isEqualTo("5001");
      assertThat(JsonPath.<Object>read(json, "$.implementationCost")).isEqualTo(5);
      assertThat(JsonPath.<Object>read(json, "$.maintenanceCost")).isEqualTo(3);
      assertThat(JsonPath.<Object>read(json, "$.costUnit")).isEqualTo("STORY_POINT");
      assertThat(JsonPath.<Object>read(json, "$.estimatedBy")).isEqualTo("8003");
      assertThat(JsonPath.<Object>read(json, "$.estimatedAt"))
          .isEqualTo("2026-12-20T15:45:30.123456");
    }

    @Test
    @DisplayName("維持コストのない見積りでは、応答の維持コストはnullになる（M3）")
    void shouldReturnNullMaintenanceCost() throws Exception {
      givenEstimated(5, null, CostUnit.PERSON_DAY);

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
      assertThat(body.get("maintenanceCost")).isNull();
      assertThat(body.get("implementationCost")).isEqualTo(5);
    }

    @Test
    @DisplayName("見積もったとき、パスの要求項目IDと本文の操作者・実装コスト・維持コスト・単位をコスト見積りコマンドへ渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenEstimated();

      put(validBody());

      EstimateCostCommand command = executedCommand();
      assertThat(command.backlogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.implementationCost()).isEqualTo(5);
      assertThat(command.maintenanceCost()).isEqualTo(3);
      assertThat(command.costUnit()).isEqualTo(CostUnit.STORY_POINT);
    }

    @Test
    @DisplayName("2つの単位のコード値のどれでも200で見積もれ、その単位がコマンドへ渡る（UC-PR-007 制約1）")
    void shouldAcceptAllCostUnits() throws Exception {
      for (CostUnit unit : CostUnit.values()) {
        reset(estimateCostCommandService);
        givenEstimated(5, null, unit);

        MvcResult result = put(bodyWith("costUnit", quoted(unit.name())));

        assertThat(result.getResponse().getStatus()).as("unit %s", unit).isEqualTo(200);
        assertThat(executedCommand().costUnit()).isEqualTo(unit);
      }
    }

    @Test
    @DisplayName("維持コストを省略・nullにしても200で見積もれ、コマンドにはnullが渡る（必須は実装コストだけ、M3）")
    void shouldAcceptMissingMaintenanceCost() throws Exception {
      for (String token : Arrays.asList(null, "null")) {
        reset(estimateCostCommandService);
        givenEstimated(5, null, CostUnit.STORY_POINT);

        MvcResult result = put(bodyWith("maintenanceCost", token));

        assertThat(result.getResponse().getStatus()).as("token %s", token).isEqualTo(200);
        EstimateCostCommand command = executedCommand();
        assertThat(command.implementationCost()).isEqualTo(5);
        assertThat(command.maintenanceCost()).isNull();
      }
    }

    @Test
    @DisplayName("実装コスト・維持コストの下限COST_MINと上限COST_MAXは200で受け付け、その整数がコマンドへ渡る（INF-PR-05 Integer、境界値）")
    void shouldAcceptBoundaries() throws Exception {
      for (int boundary : List.of(CostEstimate.COST_MIN, CostEstimate.COST_MAX)) {
        reset(estimateCostCommandService);
        givenEstimated();
        Map<String, String> fields = validFields();
        fields.put("implementationCost", String.valueOf(boundary));
        fields.put("maintenanceCost", String.valueOf(boundary));

        MvcResult result = put(body(fields));

        assertThat(result.getResponse().getStatus()).as("boundary %s", boundary).isEqualTo(200);
        EstimateCostCommand command = executedCommand();
        assertThat(command.implementationCost()).isEqualTo(boundary);
        assertThat(command.maintenanceCost()).isEqualTo(boundary);
      }
    }
  }

  @Nested
  @DisplayName("リクエストの入力不正は400（RFC 9457）で、サービスを呼ばない")
  class BadRequest {

    @Test
    @DisplayName("実装コストを省略・nullにしたとき、400でimplementationCostを返す（代替フロー3a コストが未入力、M3）")
    void shouldRejectMissingImplementationCost() throws Exception {
      MvcResult missing = put(bodyWith("implementationCost", null));
      MvcResult nullValue = put(bodyWith("implementationCost", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("implementationCost");
      assertProblem(nullValue, 400);
      assertThat(detail(nullValue)).contains("implementationCost");
      verifyNoInteractions(estimateCostCommandService);
    }

    @Test
    @DisplayName("実装コスト・維持コストが下限より小さい（0・負数）とき、400でその項目名を返す（1以上、M4）")
    void shouldRejectCostsBelowMin() throws Exception {
      for (String field : COST_FIELDS) {
        for (String token : List.of(String.valueOf(CostEstimate.COST_MIN - 1), "-1")) {
          MvcResult result = put(bodyWith(field, token));

          assertProblem(result, 400);
          assertThat(detail(result)).as("%s %s", field, token).contains(field);
        }
      }
      verifyNoInteractions(estimateCostCommandService);
    }

    @Test
    @DisplayName("実装コスト・維持コストが上限COST_MAXを超えるとき、500にせず400でその項目名を返す（INF-PR-05 Integer、M4）")
    void shouldRejectCostsAboveMax() throws Exception {
      String aboveMax = String.valueOf((long) CostEstimate.COST_MAX + 1);
      for (String field : COST_FIELDS) {
        MvcResult result = put(bodyWith(field, aboveMax));

        assertProblem(result, 400);
        assertThat(detail(result)).as(field).contains(field);
      }
      verifyNoInteractions(estimateCostCommandService);
    }

    @Test
    @DisplayName("実装コスト・維持コストが小数（1.5）のとき、整数に丸めずに400でその項目名を返す（INF-PR-05 Integer、M4）")
    void shouldRejectFractionalCosts() throws Exception {
      for (String field : COST_FIELDS) {
        MvcResult result = put(bodyWith(field, "1.5"));

        assertProblem(result, 400);
        assertThat(detail(result)).as(field).contains(field);
      }
      verifyNoInteractions(estimateCostCommandService);
    }

    @Test
    @DisplayName("実装コスト・維持コストが数値として読めないとき、400となる")
    void shouldRejectNonNumericCosts() throws Exception {
      for (String field : COST_FIELDS) {
        assertProblem(put(bodyWith(field, quoted("たくさん"))), 400);
      }
      verifyNoInteractions(estimateCostCommandService);
    }

    @Test
    @DisplayName("単位を省略・nullにしたとき、400でcostUnitを返す（制約1、M5）")
    void shouldRejectMissingCostUnit() throws Exception {
      MvcResult missing = put(bodyWith("costUnit", null));
      MvcResult nullValue = put(bodyWith("costUnit", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("costUnit");
      assertProblem(nullValue, 400);
      assertThat(detail(nullValue)).contains("costUnit");
      verifyNoInteractions(estimateCostCommandService);
    }

    @Test
    @DisplayName("単位が2つのコード値以外（未知のコード・空文字・日本語ラベル）のとき、400となる（制約1、ADR-003）")
    void shouldRejectUnknownCostUnit() throws Exception {
      for (String token : List.of(quoted("UNKNOWN"), quoted(""), quoted("人日"))) {
        MvcResult result = put(bodyWith("costUnit", token));

        assertProblem(result, 400);
      }
      verifyNoInteractions(estimateCostCommandService);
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
      verifyNoInteractions(estimateCostCommandService);
    }

    @Test
    @DisplayName("要求項目ID・操作者IDが数値でないとき、400となる（spec「数値でないIDは400」）")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult backlogItemId = put("abc", validBody());
      MvcResult actorId = put(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(backlogItemId, 400);
      assertProblem(actorId, 400);
      verifyNoInteractions(estimateCostCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = put("{\"implementationCost\":");

      assertProblem(result, 400);
      verifyNoInteractions(estimateCostCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("操作者が所属チームの開発者でないとき、403となる（ACT-04、M2）")
    void shouldReturnForbidden() throws Exception {
      when(estimateCostCommandService.execute(any()))
          .thenThrow(
              new PriorityDecisionPermissionDeniedException(
                  "Only a developer of the team can estimate cost: team 2001"));

      assertProblem(put(validBody()), 403);
    }

    @Test
    @DisplayName("要求項目が存在しないとき（EntityNotFoundException）、404となり、サービスのメッセージをdetailに返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      String message = "Backlog item not found: 5001";
      when(estimateCostCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("同時の見積もりと競合したとき（CostEstimateConflictException）、409となり、原因のメッセージや他の操作（評価基準・価値スコア・Kano分類・リスク評価）の文言をdetailに含めない")
    void shouldReturnConflict() throws Exception {
      when(estimateCostCommandService.execute(any()))
          .thenThrow(
              new CostEstimateConflictException(
                  "Cost of the backlog item was estimated by another request",
                  new OptimisticLockingFailureException(
                      "Row was updated or deleted by another transaction: secret_detail")));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
      assertThat(detail(result))
          .doesNotContainIgnoringCase("secret_detail")
          .doesNotContainIgnoringCase("another transaction")
          .doesNotContainIgnoringCase("evaluation criteria")
          .doesNotContainIgnoringCase("value score")
          .doesNotContainIgnoringCase("kano")
          .doesNotContainIgnoringCase("risk");
    }

    @Test
    @DisplayName("403・404・409のエラー応答はProblem Detailsのtitle・status・detailを持ち、スタックトレースを含めない（RFC 9457）")
    void shouldReturnProblemWithoutStackTrace() throws Exception {
      when(estimateCostCommandService.execute(any()))
          .thenThrow(new PriorityDecisionPermissionDeniedException("denied"))
          .thenThrow(new EntityNotFoundException("Backlog item not found: 5001"))
          .thenThrow(
              new CostEstimateConflictException(
                  "Cost of the backlog item was estimated by another request",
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
