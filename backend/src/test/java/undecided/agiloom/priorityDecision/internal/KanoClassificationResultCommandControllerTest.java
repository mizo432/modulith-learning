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
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano 分類 API（PUT /api/v1/backlog-items/{backlogItemId}/kano-category）のテスト（UC-PR-005 Kano分類を行う）。
 *
 * <p>例外の変換は PriorityDecisionExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。Kano カテゴリの必須（代替フロー3a）と 5 つのコード値であること（制約1）、
 * 操作者の必須はリクエストで検証し、サービスを呼ばない（docs/plans/issue-1020-plan.md D2）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("KanoClassificationResultCommandControllerのKano分類APIのテスト（UC-PR-005）")
class KanoClassificationResultCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId RESULT_ID = SnowflakeId.of(9401L);
  private static final LocalDateTime EVALUATED_AT =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 123_456_000);

  @Mock private ClassifyKanoCategoryCommandService classifyKanoCategoryCommandService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new KanoClassificationResultCommandController(classifyKanoCategoryCommandService))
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
    fields.put("kanoCategory", quoted("ATTRACTIVE"));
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
    return bodyWith("kanoCategory", quoted("ATTRACTIVE"));
  }

  private MvcResult put(String backlogItemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put("/api/v1/backlog-items/" + backlogItemId + "/kano-category")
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

  /** サービスが保存した分類結果（Kano カテゴリは指定した値）を返す状態にする。 */
  private void givenClassified(KanoCategory category) {
    KanoClassificationResult classified =
        KanoClassificationResult.classify(
            RESULT_ID, BACKLOG_ITEM_ID, category, ACTOR_ID, EVALUATED_AT);
    when(classifyKanoCategoryCommandService.execute(any())).thenReturn(classified);
  }

  private ClassifyKanoCategoryCommand executedCommand() {
    ArgumentCaptor<ClassifyKanoCategoryCommand> captor =
        ArgumentCaptor.forClass(ClassifyKanoCategoryCommand.class);
    verify(classifyKanoCategoryCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("分類できる場合（基本フロー2〜6）")
  class Success {

    @Test
    @DisplayName("分類したとき、200で保存した分類結果を返す（IDは文字列、Kanoカテゴリはコード値、評価者・評価日時を持つ、D2）")
    void shouldReturnClassificationResult() throws Exception {
      givenClassified(KanoCategory.ATTRACTIVE);

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9401");
      assertThat(JsonPath.<Object>read(json, "$.backlogItemId")).isEqualTo("5001");
      assertThat(JsonPath.<Object>read(json, "$.kanoCategory")).isEqualTo("ATTRACTIVE");
      assertThat(JsonPath.<Object>read(json, "$.evaluatedBy")).isEqualTo("8002");
      assertThat(JsonPath.<Object>read(json, "$.evaluatedAt"))
          .isEqualTo("2026-12-20T15:45:30.123456");
    }

    @Test
    @DisplayName("分類したとき、パスの要求項目IDと本文の操作者・Kanoカテゴリを分類コマンドへ渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenClassified(KanoCategory.ATTRACTIVE);

      put(validBody());

      ClassifyKanoCategoryCommand command = executedCommand();
      assertThat(command.backlogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.kanoCategory()).isEqualTo(KanoCategory.ATTRACTIVE);
    }

    @Test
    @DisplayName("5つのKanoカテゴリのコード値のどれでも200で分類でき、そのカテゴリがコマンドへ渡る（UC-PR-005 制約1）")
    void shouldAcceptAllCategories() throws Exception {
      for (KanoCategory category : KanoCategory.values()) {
        reset(classifyKanoCategoryCommandService);
        givenClassified(category);

        MvcResult result = put(bodyWith("kanoCategory", quoted(category.name())));

        assertThat(result.getResponse().getStatus()).as("category %s", category).isEqualTo(200);
        assertThat(executedCommand().kanoCategory()).isEqualTo(category);
      }
    }
  }

  @Nested
  @DisplayName("リクエストの入力不正は400（RFC 9457）で、サービスを呼ばない")
  class BadRequest {

    @Test
    @DisplayName("Kanoカテゴリを省略・nullにしたとき、400でkanoCategoryを返す（代替フロー3a カテゴリが未選択）")
    void shouldRejectMissingKanoCategory() throws Exception {
      MvcResult missing = put(bodyWith("kanoCategory", null));
      MvcResult nullValue = put(bodyWith("kanoCategory", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("kanoCategory");
      assertProblem(nullValue, 400);
      assertThat(detail(nullValue)).contains("kanoCategory");
      verifyNoInteractions(classifyKanoCategoryCommandService);
    }

    @Test
    @DisplayName("Kanoカテゴリが5つのコード値以外（未知のコード・空文字・日本語ラベル）のとき、400となる（制約1）")
    void shouldRejectUnknownKanoCategory() throws Exception {
      for (String token : List.of(quoted("UNKNOWN"), quoted(""), quoted("魅力的品質"))) {
        MvcResult result = put(bodyWith("kanoCategory", token));

        assertProblem(result, 400);
      }
      verifyNoInteractions(classifyKanoCategoryCommandService);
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
      verifyNoInteractions(classifyKanoCategoryCommandService);
    }

    @Test
    @DisplayName("要求項目ID・操作者IDが数値でないとき、400となる（spec「数値でないIDは400」）")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult backlogItemId = put("abc", validBody());
      MvcResult actorId = put(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(backlogItemId, 400);
      assertProblem(actorId, 400);
      verifyNoInteractions(classifyKanoCategoryCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = put("{\"kanoCategory\":");

      assertProblem(result, 400);
      verifyNoInteractions(classifyKanoCategoryCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("操作者が所属チームのPOでないとき、403となる（ACT-02）")
    void shouldReturnForbidden() throws Exception {
      when(classifyKanoCategoryCommandService.execute(any()))
          .thenThrow(
              new PriorityDecisionPermissionDeniedException(
                  "Only the product owner of the team can classify kano category: team 2001"));

      assertProblem(put(validBody()), 403);
    }

    @Test
    @DisplayName("要求項目が存在しないとき（EntityNotFoundException）、404となり、サービスのメッセージをdetailに返す（前置条件）")
    void shouldReturnNotFound() throws Exception {
      String message = "Backlog item not found: 5001";
      when(classifyKanoCategoryCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("同時の分類と競合したとき（KanoClassificationConflictException）、409となり、原因のメッセージや評価基準・価値スコアの文言をdetailに含めない（D7）")
    void shouldReturnConflict() throws Exception {
      when(classifyKanoCategoryCommandService.execute(any()))
          .thenThrow(
              new KanoClassificationConflictException(
                  "Kano category was classified by another request",
                  new OptimisticLockingFailureException(
                      "Row was updated or deleted by another transaction: secret_detail")));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
      assertThat(detail(result))
          .doesNotContainIgnoringCase("secret_detail")
          .doesNotContainIgnoringCase("another transaction")
          .doesNotContainIgnoringCase("evaluation criteria")
          .doesNotContainIgnoringCase("value score");
    }

    @Test
    @DisplayName("403・404・409のエラー応答はProblem Detailsのtitle・status・detailを持ち、スタックトレースを含めない（RFC 9457）")
    void shouldReturnProblemWithoutStackTrace() throws Exception {
      when(classifyKanoCategoryCommandService.execute(any()))
          .thenThrow(new PriorityDecisionPermissionDeniedException("denied"))
          .thenThrow(new EntityNotFoundException("Backlog item not found: 5001"))
          .thenThrow(
              new KanoClassificationConflictException(
                  "Kano category was classified by another request",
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
