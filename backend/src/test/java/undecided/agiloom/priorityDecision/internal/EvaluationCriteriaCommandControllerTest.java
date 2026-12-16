package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.dao.DataIntegrityViolationException;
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
 * 評価基準定義API（POST /api/v1/products/{productId}/evaluation-criteria）のテスト（UC-PR-001）。
 *
 * <p>例外の変換は PriorityDecisionExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。項目単位の入力（必須・最大文字数・重みの範囲と桁数・カテゴリのコード値）は
 * リクエストで検証し、サービスを呼ばない。項目をまたぐ規則（4 カテゴリ必須・合計 100・重複）はドメインが検証し、サービスの例外を
 * 400 に変換する。最大文字数・重みの範囲は EvaluationCriteria の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("EvaluationCriteriaCommandControllerのテスト（UC-PR-001 評価基準を定義する）")
class EvaluationCriteriaCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9101L);
  private static final String REMARKS = "四半期ごとに見直す";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 16, 10, 30);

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

  /** 4 カテゴリを 1 項目ずつ含み、重みの合計が 100 の評価項目（40 + 20 + 25 + 15）。 */
  private static List<Map<String, String>> validItemFields() {
    List<Map<String, String>> items = new ArrayList<>();
    items.add(itemFields("VALUE", "顧客価値", "40"));
    items.add(itemFields("KANO", "Kano分類", "20"));
    items.add(itemFields("RISK", "技術リスク", "25"));
    items.add(itemFields("COST", "開発コスト", "15"));
    return items;
  }

  private static String itemsJson(List<Map<String, String>> items) {
    return items.stream()
        .map(EvaluationCriteriaCommandControllerTest::json)
        .collect(Collectors.joining(",", "[", "]"));
  }

  /** 正しい本文の項目（値は JSON のトークン）。テストごとに項目を差し替え・削除して使う。 */
  private static Map<String, String> validFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("actorEmployeeId", quoted(String.valueOf(ACTOR_ID.value())));
    fields.put("remarks", quoted(REMARKS));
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

  private static EvaluationCriteria definedCriteria(@Nullable String remarks) {
    return EvaluationCriteria.define(
        CRITERIA_ID,
        PRODUCT_ID,
        List.of(
            item(9201L, EvaluationCategory.VALUE, "顧客価値", "40"),
            item(9202L, EvaluationCategory.KANO, "Kano分類", "20"),
            item(9203L, EvaluationCategory.RISK, "技術リスク", "25"),
            item(9204L, EvaluationCategory.COST, "開発コスト", "15")),
        remarks,
        ACTOR_ID,
        CREATED_AT);
  }

  /** サービスが評価基準を登録し、登録した評価基準を参照できる状態にする。 */
  private void givenDefined(EvaluationCriteria criteria) {
    when(defineEvaluationCriteriaCommandService.execute(any())).thenReturn(CRITERIA_ID);
    when(evaluationCriteriaQueryService.findById(CRITERIA_ID)).thenReturn(Optional.of(criteria));
  }

  private DefineEvaluationCriteriaCommand executedCommand() {
    ArgumentCaptor<DefineEvaluationCriteriaCommand> captor =
        ArgumentCaptor.forClass(DefineEvaluationCriteriaCommand.class);
    verify(defineEvaluationCriteriaCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("定義できる場合（基本フロー3〜6）")
  class Success {

    @Test
    @DisplayName("定義したとき、201で登録した評価基準を返す（IDは文字列、状態は定義済みのコード値、評価項目は入力の順）")
    void shouldReturnCreatedCriteria() throws Exception {
      givenDefined(definedCriteria(REMARKS));

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
      assertThat(JsonPath.<Object>read(json, "$.productId")).isEqualTo("1001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEFINED");
      assertThat(JsonPath.<Object>read(json, "$.remarks")).isEqualTo(REMARKS);
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-16T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-16T10:30:00");
      assertThat(JsonPath.<List<String>>read(json, "$.items[*].category"))
          .containsExactly("VALUE", "KANO", "RISK", "COST");
      assertThat(JsonPath.<List<String>>read(json, "$.items[*].name"))
          .containsExactly("顧客価値", "Kano分類", "技術リスク", "開発コスト");
      assertThat(JsonPath.<List<Number>>read(json, "$.items[*].weight"))
          .extracting(weight -> new BigDecimal(weight.toString()))
          .usingElementComparator(BigDecimal::compareTo)
          .containsExactly(
              new BigDecimal("40"),
              new BigDecimal("20"),
              new BigDecimal("25"),
              new BigDecimal("15"));
    }

    @Test
    @DisplayName("定義したとき、パスのプロダクトIDと本文の操作者・備考・評価項目（カテゴリ・項目名・重み）を入力の順にコマンドへ渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenDefined(definedCriteria(REMARKS));

      post(validBody());

      DefineEvaluationCriteriaCommand command = executedCommand();
      assertThat(command.productId()).isEqualTo(PRODUCT_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.remarks()).isEqualTo(REMARKS);
      assertThat(command.items())
          .extracting(
              EvaluationCriterionItemInput::category,
              EvaluationCriterionItemInput::name)
          .containsExactly(
              tuple(EvaluationCategory.VALUE, "顧客価値"),
              tuple(EvaluationCategory.KANO, "Kano分類"),
              tuple(EvaluationCategory.RISK, "技術リスク"),
              tuple(EvaluationCategory.COST, "開発コスト"));
      assertThat(command.items())
          .extracting(EvaluationCriterionItemInput::weight)
          .usingElementComparator(BigDecimal::compareTo)
          .containsExactly(
              new BigDecimal("40"),
              new BigDecimal("20"),
              new BigDecimal("25"),
              new BigDecimal("15"));
    }

    @Test
    @DisplayName("備考を省略したとき、201で定義でき、コマンドの備考はnullになる（INF-PR-01 備考は任意）")
    void shouldAcceptMissingRemarks() throws Exception {
      givenDefined(definedCriteria(null));

      MvcResult result = post(bodyWith("remarks", null));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      assertThat(executedCommand().remarks()).isNull();
    }

    @Test
    @DisplayName("重みが小数2桁（WEIGHT_FRACTION_DIGITS）ちょうどのとき、201で定義でき、値は丸められずにコマンドへ渡る（ADR-002）")
    void shouldAcceptMaxFractionDigits() throws Exception {
      givenDefined(definedCriteria(REMARKS));
      String weight = "39." + "9".repeat(EvaluationCriteria.WEIGHT_FRACTION_DIGITS);

      MvcResult result = post(bodyWithFirstItem("weight", weight));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      assertThat(executedCommand().items().get(0).weight())
          .isEqualByComparingTo(new BigDecimal(weight));
    }

    @Test
    @DisplayName("項目名・備考が最大文字数ちょうど、重みが下限（WEIGHT_MIN）ちょうどのとき、201で定義できる（ADR-002）")
    void shouldAcceptBoundaryValues() throws Exception {
      givenDefined(definedCriteria(REMARKS));
      List<Map<String, String>> items = validItemFields();
      items.get(0).put("name", quoted("あ".repeat(EvaluationCriteria.ITEM_NAME_MAX_LENGTH)));
      items.get(1).put("weight", EvaluationCriteria.WEIGHT_MIN);
      Map<String, String> fields = validFields();
      fields.put("items", itemsJson(items));
      fields.put("remarks", quoted("い".repeat(EvaluationCriteria.REMARKS_MAX_LENGTH)));

      MvcResult result = post(json(fields));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }
  }

  @Nested
  @DisplayName("必須項目の未入力・空白（代替フロー3a、BR-PR-01）は400で、サービスを呼ばない")
  class RequiredFields {

    @Test
    @DisplayName("評価項目を省略・空配列にしたとき、400でitemsを返す（代替フロー3a）")
    void shouldRejectMissingItems() throws Exception {
      MvcResult missing = post(bodyWith("items", null));
      MvcResult empty = post(bodyWith("items", "[]"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("items");
      assertProblem(empty, 400);
      assertThat(detail(empty)).contains("items");
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("評価項目の項目名を省略・空・空白にしたとき、400でitems[0].nameを返す（BR-PR-01 名前は必須）")
    void shouldRejectMissingItemName() throws Exception {
      MvcResult missing = post(bodyWithFirstItem("name", null));
      MvcResult empty = post(bodyWithFirstItem("name", quoted("")));
      MvcResult blank = post(bodyWithFirstItem("name", quoted("  ")));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("items[0].name");
      assertProblem(empty, 400);
      assertThat(detail(empty)).contains("items[0].name");
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains("items[0].name");
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("評価項目のカテゴリを省略したとき、400でitems[0].categoryを返す（BR-PR-01 カテゴリは必須）")
    void shouldRejectMissingItemCategory() throws Exception {
      MvcResult missing = post(bodyWithFirstItem("category", null));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("items[0].category");
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("評価項目の重みを省略・nullにしたとき、400でitems[0].weightを返す（基本フロー4）")
    void shouldRejectMissingItemWeight() throws Exception {
      MvcResult missing = post(bodyWithFirstItem("weight", null));
      MvcResult explicitNull = post(bodyWithFirstItem("weight", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("items[0].weight");
      assertProblem(explicitNull, 400);
      assertThat(detail(explicitNull)).contains("items[0].weight");
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("操作者IDを省略・空白にしたとき、400となる")
    void shouldRejectMissingActor() throws Exception {
      MvcResult missing = post(bodyWith("actorEmployeeId", null));
      MvcResult blank = post(bodyWith("actorEmployeeId", quoted(" ")));

      assertProblem(missing, 400);
      assertProblem(blank, 400);
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }
  }

  @Nested
  @DisplayName("評価項目の重み（WEIGHT_MIN〜WEIGHT_MAX、小数2桁まで）は範囲外・桁数超過で400となり、サービスを呼ばない")
  class Weight {

    private void assertRejectedWeight(String token) throws Exception {
      MvcResult result = post(bodyWithFirstItem("weight", token));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("items[0].weight");
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("重みが0のとき、400となる")
    void shouldRejectZero() throws Exception {
      assertRejectedWeight("0");
    }

    @Test
    @DisplayName("重みが負数のとき、400となる")
    void shouldRejectNegative() throws Exception {
      assertRejectedWeight("-1");
    }

    @Test
    @DisplayName("重みが上限（WEIGHT_MAX）を0.01超えるとき、400となる")
    void shouldRejectAboveMax() throws Exception {
      assertRejectedWeight(
          new BigDecimal(EvaluationCriteria.WEIGHT_MAX)
              .add(new BigDecimal("0.01"))
              .toPlainString());
    }

    @Test
    @DisplayName("重みが小数の桁数（WEIGHT_FRACTION_DIGITS）を1桁超えるとき、丸めて受け付けず400となる")
    void shouldRejectTooManyFractionDigits() throws Exception {
      assertRejectedWeight("39." + "9".repeat(EvaluationCriteria.WEIGHT_FRACTION_DIGITS + 1));
    }

    @Test
    @DisplayName("重みが数値として読めない文字列のとき、400となる")
    void shouldRejectNonNumeric() throws Exception {
      MvcResult result = post(bodyWithFirstItem("weight", quoted("たくさん")));

      assertProblem(result, 400);
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }
  }

  @Nested
  @DisplayName("カテゴリ・最大文字数・ID・本文の形式（ADR-002、ADR-003）は400で、サービスを呼ばない")
  class OtherBadRequest {

    @Test
    @DisplayName("カテゴリがコード値（VALUE・KANO・RISK・COST）でないとき（未知の値・小文字・日本語ラベル）、400となる（VAR-PR-02、ADR-003）")
    void shouldRejectUnknownCategory() throws Exception {
      MvcResult unknown = post(bodyWithFirstItem("category", quoted("QUALITY")));
      MvcResult lower = post(bodyWithFirstItem("category", quoted("value")));
      MvcResult label = post(bodyWithFirstItem("category", quoted("価値")));

      assertProblem(unknown, 400);
      assertProblem(lower, 400);
      assertProblem(label, 400);
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("項目名・備考が最大文字数を1文字超えるとき、400で項目名を返す（ADR-002）")
    void shouldRejectTooLongFields() throws Exception {
      MvcResult name =
          post(
              bodyWithFirstItem(
                  "name", quoted("あ".repeat(EvaluationCriteria.ITEM_NAME_MAX_LENGTH + 1))));
      MvcResult remarks =
          post(
              bodyWith(
                  "remarks", quoted("い".repeat(EvaluationCriteria.REMARKS_MAX_LENGTH + 1))));

      assertProblem(name, 400);
      assertThat(detail(name)).contains("items[0].name");
      assertProblem(remarks, 400);
      assertThat(detail(remarks)).contains("remarks");
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("プロダクトID・操作者IDが数値でないとき、400となる")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult productId = post("abc", validBody());
      MvcResult actorId = post(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(productId, 400);
      assertProblem(actorId, 400);
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post("{\"items\":");

      assertProblem(result, 400);
      verifyNoInteractions(defineEvaluationCriteriaCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("操作者がPOでないとき、403となる（ACT-02）")
    void shouldReturnForbidden() throws Exception {
      when(defineEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(
              new PriorityDecisionPermissionDeniedException(
                  "Only the product owner of the product can define evaluation criteria"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("評価基準が定義済みのとき（IllegalStateException）、409となり、サービスのメッセージをdetailに返す（前置条件）")
    void shouldReturnConflict() throws Exception {
      String message = "Evaluation criteria already defined: product 1001";
      when(defineEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("一意制約の違反がサービスから伝わったとき、409となり、DBのメッセージをdetailに含めない")
    void shouldReturnConflictWithoutDbMessage() throws Exception {
      when(defineEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(
              new DataIntegrityViolationException(
                  "duplicate key value violates unique constraint uk_secret_detail"));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(detail(result))
          .doesNotContainIgnoringCase("duplicate key")
          .doesNotContainIgnoringCase("uk_secret_detail");
    }

    @Test
    @DisplayName("ドメインが項目をまたぐ規則で入力を拒否したとき（必須カテゴリ不足・合計が100でない、IllegalArgumentException）、400となりメッセージをdetailに返す（代替フロー3a・制約1・制約2）")
    void shouldReturnBadRequestForDomainRejection() throws Exception {
      String message = "Evaluation items must include categories: COST";
      when(defineEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException(message));

      MvcResult result = post(validBody());

      assertProblem(result, 400);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("エラー応答はProblem Detailsのtitle・status・detailを持ち、スタックトレースを含めない（RFC 9457）")
    void shouldReturnProblemWithoutStackTrace() throws Exception {
      when(defineEvaluationCriteriaCommandService.execute(any()))
          .thenThrow(new IllegalStateException("Evaluation criteria already defined"));

      MvcResult result = post(validBody());

      String json = result.getResponse().getContentAsString();
      Map<String, Object> body = JsonPath.read(json, "$");
      assertThat(body).containsKeys("title", "status", "detail");
      assertThat(body).doesNotContainKeys("trace", "stackTrace", "exception");
      assertThat(json).doesNotContain("at undecided.").doesNotContain("java.lang.");
    }
  }
}
