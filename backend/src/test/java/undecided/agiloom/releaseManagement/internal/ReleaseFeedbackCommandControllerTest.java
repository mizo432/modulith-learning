package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック収集API（POST /api/v1/release-plans/{releasePlanId}/feedbacks）のテスト（UC-AD-015）。
 *
 * <p>例外の変換は既存の ReleasePlanExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。ハンドラーは {@code assignableTypes} に挙げたコントローラーにだけ適用される
 * ため、新しいコントローラーを加え忘れると problem+json にならない。最大文字数は Feedback の定数を基準に組み立て、数値を直書きしない
 * （ADR-002）。requirementBacklog の /api/v1/feedbacks とは別のパスにする（docs/plans/issue-788-plan.md F6）。プロダクトでの役割は
 * 判定しないため、操作者 ID は受け取らない（F1）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleaseFeedbackCommandControllerのテスト（UC-AD-015 フィードバックを収集する）")
class ReleaseFeedbackCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final String USER_NAME = "山田 花子";
  private static final String CONTENT = "検索結果の並び順を保存できるようにしてほしい";
  private static final String CATEGORY = "FEATURE_REQUEST";
  private static final String IMPORTANCE = "HIGH";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  @Mock private CollectFeedbackCommandService collectFeedbackCommandService;
  @Mock private ReleaseFeedbackQueryService releaseFeedbackQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new ReleaseFeedbackCommandController(
                    collectFeedbackCommandService, releaseFeedbackQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** JSON の文字列値として引用符で囲む。 */
  private static String quoted(String value) {
    return "\"" + value + "\"";
  }

  /** 正しい本文の項目（値は JSON のトークン）。分類・重要度は任意のため含めない。テストごとに項目を差し替え・削除して使う。 */
  private static Map<String, String> validFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("userName", quoted(USER_NAME));
    fields.put("content", quoted(CONTENT));
    return fields;
  }

  private static String json(Map<String, String> fields) {
    return fields.entrySet().stream()
        .map(e -> quoted(e.getKey()) + ":" + e.getValue())
        .collect(Collectors.joining(",", "{", "}"));
  }

  /** 1 つの項目を差し替えた本文。token が null ならその項目を本文に含めない。 */
  private static String bodyWith(String field, @Nullable String token) {
    Map<String, String> fields = validFields();
    if (token == null) {
      fields.remove(field);
    } else {
      fields.put(field, token);
    }
    return json(fields);
  }

  private static String validBody() {
    return json(validFields());
  }

  private static String fullBody() {
    Map<String, String> fields = validFields();
    fields.put("category", quoted(CATEGORY));
    fields.put("importance", quoted(IMPORTANCE));
    return json(fields);
  }

  private MvcResult post(String releasePlanId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/release-plans/" + releasePlanId + "/feedbacks")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(String body) throws Exception {
    return post(String.valueOf(RELEASE_PLAN_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  private static String title(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.title");
  }

  private static Feedback collected(
      String userName, String content, @Nullable String category, @Nullable String importance) {
    return Feedback.collect(
        FEEDBACK_ID, RELEASE_PLAN_ID, userName, content, category, importance, CREATED_AT);
  }

  /** サービスがフィードバックを登録し、登録したフィードバックを参照できる状態にする。 */
  private void givenCollected(Feedback feedback) {
    when(collectFeedbackCommandService.execute(any())).thenReturn(FEEDBACK_ID);
    when(releaseFeedbackQueryService.findById(FEEDBACK_ID)).thenReturn(Optional.of(feedback));
  }

  private CollectFeedbackCommand executedCommand() {
    ArgumentCaptor<CollectFeedbackCommand> captor =
        ArgumentCaptor.forClass(CollectFeedbackCommand.class);
    verify(collectFeedbackCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("収集できる場合（基本フロー3〜6）")
  class Success {

    @Test
    @DisplayName("収集したとき、201で登録したフィードバックを返す（IDは文字列、状態は新規のコード値）")
    void shouldReturnCreatedFeedback() throws Exception {
      givenCollected(collected(USER_NAME, CONTENT, CATEGORY, IMPORTANCE));

      MvcResult result = post(fullBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9501");
      assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.userName")).isEqualTo(USER_NAME);
      assertThat(JsonPath.<Object>read(json, "$.content")).isEqualTo(CONTENT);
      assertThat(JsonPath.<Object>read(json, "$.category")).isEqualTo(CATEGORY);
      assertThat(JsonPath.<Object>read(json, "$.importance")).isEqualTo(IMPORTANCE);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("NEW");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-15T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-15T10:30:00");
    }

    @Test
    @DisplayName("収集したとき、パスの計画IDと本文の利用者名・内容・分類・重要度をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenCollected(collected(USER_NAME, CONTENT, CATEGORY, IMPORTANCE));

      post(fullBody());

      CollectFeedbackCommand command = executedCommand();
      assertThat(command.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(command.userName()).isEqualTo(USER_NAME);
      assertThat(command.content()).isEqualTo(CONTENT);
      assertThat(command.category()).isEqualTo(CATEGORY);
      assertThat(command.importance()).isEqualTo(IMPORTANCE);
    }

    @Test
    @DisplayName("分類・重要度を省略したとき、201で収集でき、コマンドの分類・重要度はnullになる（任意）")
    void shouldAcceptMissingCategoryAndImportance() throws Exception {
      givenCollected(collected(USER_NAME, CONTENT, null, null));

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      CollectFeedbackCommand command = executedCommand();
      assertThat(command.category()).isNull();
      assertThat(command.importance()).isNull();
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.category")).isNull();
      assertThat(JsonPath.<Object>read(json, "$.importance")).isNull();
    }

    @Test
    @DisplayName("分類・重要度を明示的にnullにしたとき、201で収集できる（任意）")
    void shouldAcceptExplicitNullCategoryAndImportance() throws Exception {
      givenCollected(collected(USER_NAME, CONTENT, null, null));
      Map<String, String> fields = validFields();
      fields.put("category", "null");
      fields.put("importance", "null");

      MvcResult result = post(json(fields));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("分類・重要度が空文字・空白だけのとき、入力の形式違反（400）にせず201で収集できる（未入力として扱う、F5）")
    void shouldAcceptBlankCategoryAndImportance() throws Exception {
      givenCollected(collected(USER_NAME, CONTENT, null, null));
      Map<String, String> empty = validFields();
      empty.put("category", quoted(""));
      empty.put("importance", quoted(""));
      Map<String, String> blank = validFields();
      blank.put("category", quoted("  "));
      blank.put("importance", quoted("  "));

      MvcResult emptyResult = post(json(empty));
      MvcResult blankResult = post(json(blank));

      assertThat(emptyResult.getResponse().getStatus()).isEqualTo(201);
      assertThat(blankResult.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("利用者名・内容・分類・重要度が最大文字数ちょうどのとき、201で収集できる（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String userName = "あ".repeat(Feedback.USER_NAME_MAX_LENGTH);
      String content = "い".repeat(Feedback.CONTENT_MAX_LENGTH);
      String category = "A".repeat(Feedback.CATEGORY_MAX_LENGTH);
      String importance = "B".repeat(Feedback.IMPORTANCE_MAX_LENGTH);
      givenCollected(collected(userName, content, category, importance));
      Map<String, String> fields = new LinkedHashMap<>();
      fields.put("userName", quoted(userName));
      fields.put("content", quoted(content));
      fields.put("category", quoted(category));
      fields.put("importance", quoted(importance));

      MvcResult result = post(json(fields));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }
  }

  @Nested
  @DisplayName("必須項目の未入力・空白（代替フロー3a、UC 制約1、INF-AD-07 必須）は400で項目名を返し、サービスを呼ばない")
  class RequiredFields {

    private void assertRejectedMissingAndBlank(String field) throws Exception {
      MvcResult missing = post(bodyWith(field, null));
      MvcResult explicitNull = post(bodyWith(field, "null"));
      MvcResult empty = post(bodyWith(field, quoted("")));
      MvcResult blank = post(bodyWith(field, quoted("  ")));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains(field);
      assertProblem(explicitNull, 400);
      assertThat(detail(explicitNull)).contains(field);
      assertProblem(empty, 400);
      assertThat(detail(empty)).contains(field);
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains(field);
      verifyNoInteractions(collectFeedbackCommandService);
    }

    @Test
    @DisplayName("内容を省略・null・空・空白にしたとき、400でcontentを返す（UC 制約1）")
    void shouldRejectMissingContent() throws Exception {
      assertRejectedMissingAndBlank("content");
    }

    @Test
    @DisplayName("利用者名を省略・null・空・空白にしたとき、400でuserNameを返す（INF-AD-07 必須、F2）")
    void shouldRejectMissingUserName() throws Exception {
      assertRejectedMissingAndBlank("userName");
    }
  }

  @Nested
  @DisplayName("最大文字数・形式・ID（UC 制約2、ADR-002、ADR-004）は400で、サービスを呼ばない")
  class OtherBadRequest {

    @Test
    @DisplayName("内容が2000文字を1文字超えるとき、400でcontentを返す（UC 制約2）")
    void shouldRejectTooLongContent() throws Exception {
      MvcResult result =
          post(bodyWith("content", quoted("い".repeat(Feedback.CONTENT_MAX_LENGTH + 1))));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("content");
      verifyNoInteractions(collectFeedbackCommandService);
    }

    @Test
    @DisplayName("利用者名・分類・重要度が最大文字数を1文字超えるとき、400で項目名を返す")
    void shouldRejectTooLongOtherFields() throws Exception {
      MvcResult userName =
          post(bodyWith("userName", quoted("あ".repeat(Feedback.USER_NAME_MAX_LENGTH + 1))));
      MvcResult category =
          post(bodyWith("category", quoted("A".repeat(Feedback.CATEGORY_MAX_LENGTH + 1))));
      MvcResult importance =
          post(bodyWith("importance", quoted("B".repeat(Feedback.IMPORTANCE_MAX_LENGTH + 1))));

      assertProblem(userName, 400);
      assertThat(detail(userName)).contains("userName");
      assertProblem(category, 400);
      assertThat(detail(category)).contains("category");
      assertProblem(importance, 400);
      assertThat(detail(importance)).contains("importance");
      verifyNoInteractions(collectFeedbackCommandService);
    }

    @Test
    @DisplayName("分類・重要度が英大文字とアンダースコアのコード値でないとき、400で項目名を返す（ADR-004、F5）")
    void shouldRejectInvalidCodes() throws Exception {
      MvcResult lowerCategory = post(bodyWith("category", quoted("feature_request")));
      MvcResult japaneseCategory = post(bodyWith("category", quoted("改善")));
      MvcResult lowerImportance = post(bodyWith("importance", quoted("high")));

      assertProblem(lowerCategory, 400);
      assertThat(detail(lowerCategory)).contains("category");
      assertProblem(japaneseCategory, 400);
      assertThat(detail(japaneseCategory)).contains("category");
      assertProblem(lowerImportance, 400);
      assertThat(detail(lowerImportance)).contains("importance");
      verifyNoInteractions(collectFeedbackCommandService);
    }

    @Test
    @DisplayName("計画IDが数値でないとき、400のproblem+jsonとなる")
    void shouldRejectNonNumericPlanId() throws Exception {
      MvcResult result = post("abc", validBody());

      assertProblem(result, 400);
      assertThat(title(result)).isEqualTo("Bad Request");
      verifyNoInteractions(collectFeedbackCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post("{\"content\":");

      assertProblem(result, 400);
      verifyNoInteractions(collectFeedbackCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("計画が存在しないとき、404となる（INF-AD-01 と多対1）")
    void shouldReturnNotFound() throws Exception {
      when(collectFeedbackCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Release plan not found: 9001"));

      MvcResult result = post(validBody());

      assertProblem(result, 404);
      assertThat(title(result)).isEqualTo("Not Found");
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400となる")
    void shouldReturnBadRequestForDomainRejection() throws Exception {
      when(collectFeedbackCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Content is required"));

      MvcResult result = post(validBody());

      assertProblem(result, 400);
    }
  }
}
