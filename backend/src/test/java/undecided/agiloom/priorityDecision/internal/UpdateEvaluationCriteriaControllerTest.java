package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準更新API（PUT /api/v1/products/{productId}/evaluation-criteria）のテスト（UC-PR-002 評価基準を更新する）。
 *
 * <p>例外の変換は PriorityDecisionExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。変更理由（必須、最大文字数）と項目単位の入力はリクエストで検証し、サービスを
 * 呼ばない。評価基準がないこと（404）と楽観ロックの競合（409）はサービスの例外を変換する。最大文字数・重みの範囲は
 * EvaluationCriteria の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("EvaluationCriteriaCommandControllerの更新APIのテスト（UC-PR-002 評価基準を更新する）")
class UpdateEvaluationCriteriaControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEFINED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9101L);
  private static final String REASON = "リスクの比重を下げ、コストを重視する";
  private static final LocalDateTime DEFINED_AT = LocalDateTime.of(2026, 12, 16, 10, 30);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 20, 15, 45);

  @Mock private DefineEvaluationCriteriaCommandService defineEvaluationCriteriaCommandService;
  @Mock private UpdateEvaluationCriteriaCommandService updateEvaluationCriteriaCommandService;
  @Mock private EvaluationCriteriaQueryService evaluationCriteriaQueryService;

  private MockMvc mockMvc;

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
  }

  /** JSON の文字列値として引用符で囲む。 */
  private static String quoted(String value) {
    return "\"" + value + "\"";
  }

  private static String json(Map<String, String> fields) {
    return fields.entrySet().stream()
        .map(e -> quoted(e.getKey()) + ":" + e.getValue())
        .collect(Collectors.joining(",", "{", "}"));
  }

  /** 評価項目 1 件の項目（値は JSON のトークン）。 */
  private static Map<String, String> itemFields(String category, String name, String weight) {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("category", quoted(category));
    fields.put("name", quoted(name));
    fields.put("weight", weight);
    return fields;
  }

  /** 定義済みと同じ組のまま重みを変えた評価項目（30 + 20 + 10 + 40）。 */
  private static List<Map<String, String>> validItemFields() {
    List<Map<String, String>> items = new ArrayList<>();
    items.add(itemFields("VALUE", "顧客価値", "30"));
    items.add(itemFields("KANO", "Kano分類", "20"));
    items.add(itemFields("RISK", "技術リスク", "10"));
    items.add(itemFields("COST", "開発コスト", "40"));
    return items;
  }

  private static String itemsJson(List<Map<String, String>> items) {
    return items.stream()
        .map(UpdateEvaluationCriteriaControllerTest::json)
        .collect(Collectors.joining(",", "[", "]"));
  }

  /** 正しい本文の項目（値は JSON のトークン）。テストごとに項目を差し替え・削除して使う。 */
  private static Map<String, String> validFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("actorEmployeeId", quoted(String.valueOf(ACTOR_ID.value())));
    fields.put("reason", quoted(REASON));
    fields.put("items", itemsJson(validItemFields()));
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
    return json(fields);
  }

  /** 1 件目の評価項目（価値）の 1 つの項目を差し替えた本文。token が null ならその項目を含めない。 */
  private static String bodyWithFirstItem(String field, @Nullable String token) {
    List<Map<String, String>> items = validItemFields();
    if (token == null) {
      items.get(0).remove(field);
    } else {
      items.get(0).put(field, token);
    }
    return bodyWith("items", itemsJson(items));
  }

  private static String validBody() {
    return json(validFields());
  }

  private MvcResult put(String productId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/products/" + productId + "/evaluation-criteria")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String body) throws Exception {
    return put(String.valueOf(PRODUCT_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  private static EvaluationCriterionItem item(
      long id, EvaluationCategory category, String name, String weight) {
    return EvaluationCriterionItem.define(
        SnowflakeId.of(id), category, name, new BigDecimal(weight));
  }

  /** 更新後の評価基準（30・20・10・40、更新日時は定義日時より後）。 */
  private static EvaluationCriteria updatedCriteria() {
    EvaluationCriteria criteria =
        EvaluationCriteria.define(
            CRITERIA_ID,
            PRODUCT_ID,
            List.of(
                item(9201L, EvaluationCategory.VALUE, "顧客価値", "40"),
                item(9202L, EvaluationCategory.KANO, "Kano分類", "20"),
                item(9203L, EvaluationCategory.RISK, "技術リスク", "25"),
                item(9204L, EvaluationCategory.COST, "開発コスト", "15")),
            null,
            DEFINED_BY,
            DEFINED_AT);
    criteria.update(
        List.of(
            item(9301L, EvaluationCategory.VALUE, "顧客価値", "30"),
            item(9302L, EvaluationCategory.KANO, "Kano分類", "20"),
            item(9303L, EvaluationCategory.RISK, "技術リスク", "10"),
            item(9304L, EvaluationCategory.COST, "開発コスト", "40")),
        UPDATED_AT);
    return criteria;
  }

  /** サービスが評価基準を更新し、更新した評価基準を参照できる状態にする。 */
  private void givenUpdated() {
    when(updateEvaluationCriteriaCommandService.execute(any())).thenReturn(CRITERIA_ID);
    when(evaluationCriteriaQueryService.findById(CRITERIA_ID))
        .thenReturn(Optional.of(updatedCriteria()));
  }

  private UpdateEvaluationCriteriaCommand executedCommand() {
    ArgumentCaptor<UpdateEvaluationCriteriaCommand> captor =
        ArgumentCaptor.forClass(UpdateEvaluationCriteriaCommand.class);
    verify(updateEvaluationCriteriaCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("更新できる場合（基本フロー3・5）")
  class Success {

    @Test
    @DisplayName("更新したとき、200で更新後の評価基準を返す（IDは文字列、状態は定義済みのコード値、評価項目は入力の順、更新日時は新しい値）")
    void shouldReturnUpdatedCriteria() throws Exception {
      givenUpdated();

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
      assertThat(JsonPath.<Object>read(json, "$.productId")).isEqualTo("1001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEFINED");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-16T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-20T15:45:00");
      assertThat(JsonPath.<List<String>>read(json, "$.items[*].category"))
          .containsExactly("VALUE", "KANO", "RISK", "COST");
      assertThat(JsonPath.<List<Number>>read(json, "$.items[*].weight"))
          .extracting(weight -> new BigDecimal(weight.toString()))
          .usingElementComparator(BigDecimal::compareTo)
          .containsExactly(
              new BigDecimal("30"),
              new BigDecimal("20"),
              new BigDecimal("10"),
              new BigDecimal("40"));
    }

    @Test
    @DisplayName("更新したとき、パスのプロダクトIDと本文の操作者・変更理由・評価項目（カテゴリ・項目名・重み）を入力の順に更新コマンドへ渡し、定義のサービスは呼ばない")
    void shouldPassRequestToCommand() throws Exception {
      givenUpdated();

      put(validBody());

      UpdateEvaluationCriteriaCommand command = executedCommand();
      assertThat(command.productId()).isEqualTo(PRODUCT_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.reason()).isEqualTo(REASON);
      assertThat(command.items())
          .extracting(EvaluationCriterionItemInput::category, EvaluationCriterionItemInput::name)
          .containsExactly(
              tuple(EvaluationCategory.VALUE, "顧客価値"),
              tuple(EvaluationCategory.KANO, "Kano分類"),
              tuple(EvaluationCategory.RISK, "技術リスク"),
              tuple(EvaluationCategory.COST, "開発コスト"));
      assertThat(command.items())
          .extracting(EvaluationCriterionItemInput::weight)
          .usingElementComparator(BigDecimal::compareTo)
          .containsExactly(
              new BigDecimal("30"),
              new BigDecimal("20"),
              new BigDecimal("10"),
              new BigDecimal("40"));
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("変更理由が最大文字数（CHANGE_REASON_MAX_LENGTH）ちょうどのとき、200で更新でき、全文がコマンドへ渡る（ADR-002）")
    void shouldAcceptReasonOfMaxLength() throws Exception {
      givenUpdated();
      String reason = "理".repeat(EvaluationCriteria.CHANGE_REASON_MAX_LENGTH);

      MvcResult result = put(bodyWith("reason", quoted(reason)));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().reason()).isEqualTo(reason);
    }
  }

  @Nested
  @DisplayName("リクエストの入力不正は400（RFC 9457）で、サービスを呼ばない")
  class BadRequest {

    @Test
    @DisplayName("変更理由を省略・空・空白にしたとき、400でreasonを返す（UC 制約2 変更理由の記録）")
    void shouldRejectMissingReason() throws Exception {
      MvcResult missing = put(bodyWith("reason", null));
      MvcResult empty = put(bodyWith("reason", quoted("")));
      MvcResult blank = put(bodyWith("reason", quoted("  ")));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("reason");
      assertProblem(empty, 400);
      assertThat(detail(empty)).contains("reason");
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains("reason");
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("変更理由が最大文字数（CHANGE_REASON_MAX_LENGTH）を1文字超えるとき、400でreasonを返す（ADR-002）")
    void shouldRejectTooLongReason() throws Exception {
      MvcResult result =
          put(
              bodyWith(
                  "reason", quoted("理".repeat(EvaluationCriteria.CHANGE_REASON_MAX_LENGTH + 1))));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("reason");
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("評価項目を省略・空配列にしたとき、400でitemsを返す（代替フロー3a）")
    void shouldRejectMissingItems() throws Exception {
      MvcResult missing = put(bodyWith("items", null));
      MvcResult empty = put(bodyWith("items", "[]"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("items");
      assertProblem(empty, 400);
      assertThat(detail(empty)).contains("items");
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("評価項目の項目名が空白・最大文字数超過、カテゴリの省略のとき、400で該当の項目を返す（BR-PR-01、ADR-002）")
    void shouldRejectInvalidItemFields() throws Exception {
      MvcResult blankName = put(bodyWithFirstItem("name", quoted("  ")));
      MvcResult longName =
          put(
              bodyWithFirstItem(
                  "name", quoted("あ".repeat(EvaluationCriteria.ITEM_NAME_MAX_LENGTH + 1))));
      MvcResult missingCategory = put(bodyWithFirstItem("category", null));

      assertProblem(blankName, 400);
      assertThat(detail(blankName)).contains("items[0].name");
      assertProblem(longName, 400);
      assertThat(detail(longName)).contains("items[0].name");
      assertProblem(missingCategory, 400);
      assertThat(detail(missingCategory)).contains("items[0].category");
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("評価項目の重みが0・上限超過・小数3桁・未入力のとき、400でitems[0].weightを返す（0より大きく100以下、小数2桁まで）")
    void shouldRejectInvalidWeights() throws Exception {
      String aboveMax =
          new BigDecimal(EvaluationCriteria.WEIGHT_MAX).add(new BigDecimal("0.01")).toPlainString();
      String tooPrecise = "29." + "9".repeat(EvaluationCriteria.WEIGHT_FRACTION_DIGITS + 1);

      for (String token : List.of("0", aboveMax, tooPrecise, "null")) {
        MvcResult result = put(bodyWithFirstItem("weight", token));

        assertProblem(result, 400);
        assertThat(detail(result)).as("weight %s", token).contains("items[0].weight");
      }
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("カテゴリがコード値でないとき（日本語ラベル）、400となる（VAR-PR-02、ADR-003）")
    void shouldRejectUnknownCategory() throws Exception {
      MvcResult result = put(bodyWithFirstItem("category", quoted("価値")));

      assertProblem(result, 400);
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("操作者IDを省略・空白にしたとき、400となる")
    void shouldRejectMissingActor() throws Exception {
      MvcResult missing = put(bodyWith("actorEmployeeId", null));
      MvcResult blank = put(bodyWith("actorEmployeeId", quoted(" ")));

      assertProblem(missing, 400);
      assertProblem(blank, 400);
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("プロダクトID・操作者IDが数値でないとき、400となる")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult productId = put("abc", validBody());
      MvcResult actorId = put(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(productId, 400);
      assertProblem(actorId, 400);
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = put("{\"items\":");

      assertProblem(result, 400);
      verifyNoInteractions(updateEvaluationCriteriaCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("操作者がPOでないとき、403となる（ACT-02）")
    void shouldReturnForbidden() throws Exception {
      when(updateEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(
              new PriorityDecisionPermissionDeniedException(
                  "Only the product owner of the product can update evaluation criteria"));

      assertProblem(put(validBody()), 403);
    }

    @Test
    @DisplayName("プロダクトに評価基準が定義されていないとき（EntityNotFoundException）、404となり、サービスのメッセージをdetailに返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      String message = "Evaluation criteria not found: product 1001";
      when(updateEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("楽観ロックの競合（OptimisticLockingFailureException）のとき、409となり、ORMのメッセージをdetailに含めず、定義済みの文言にもしない")
    void shouldReturnConflictOnOptimisticLock() throws Exception {
      when(updateEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(
              new OptimisticLockingFailureException(
                  "Row was updated or deleted by another transaction: secret_detail"));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
      assertThat(detail(result))
          .doesNotContainIgnoringCase("secret_detail")
          .doesNotContainIgnoringCase("another transaction")
          .doesNotContainIgnoringCase("already defined");
    }

    @Test
    @DisplayName("ドメインが項目をまたぐ規則で入力を拒否したとき（合計が100でない、IllegalArgumentException）、400となりメッセージをdetailに返す（代替フロー3a・制約1）")
    void shouldReturnBadRequestForDomainRejection() throws Exception {
      String message = "Total weight of evaluation items must be 100 but was 100.01";
      when(updateEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 400);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("404・409のエラー応答はProblem Detailsのtitle・status・detailを持ち、スタックトレースを含めない（RFC 9457）")
    void shouldReturnProblemWithoutStackTrace() throws Exception {
      when(updateEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Evaluation criteria not found: product 1001"))
          .thenThrow(new OptimisticLockingFailureException("conflict"));

      for (MvcResult result : List.of(put(validBody()), put(validBody()))) {
        String json = result.getResponse().getContentAsString();
        Map<String, Object> body = JsonPath.read(json, "$");
        assertThat(body).containsKeys("title", "status", "detail");
        assertThat(body).doesNotContainKeys("trace", "stackTrace", "exception");
        assertThat(json).doesNotContain("at undecided.").doesNotContain("java.lang.");
      }
    }
  }
}
