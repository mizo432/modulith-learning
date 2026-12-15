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
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証API（POST /api/v1/release-plans/{releasePlanId}/hypothesis-verifications）のテスト（UC-AD-013）。
 *
 * <p>例外の変換は既存の ReleasePlanExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。ハンドラーは {@code assignableTypes} に挙げたコントローラーにだけ適用される
 * ため、新しいコントローラーを加え忘れると problem+json にならない。最大文字数は HypothesisVerification の定数を基準に組み立て、
 * 数値を直書きしない（ADR-002）。AG-01 の仮説の API（/api/v1/hypotheses）とは別のパスにする（docs/plans/issue-786-plan.md H11）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("HypothesisVerificationCommandControllerのテスト（UC-AD-013 仮説を検証する）")
class HypothesisVerificationCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId VERIFICATION_ID = SnowflakeId.of(9401L);
  private static final String HYPOTHESIS_NAME = "オンボーディング短縮仮説";
  private static final String HYPOTHESIS_CONTENT = "初回ログイン時のチュートリアルを短くすると、7日継続率が上がる";
  private static final String EXPECTED_RESULT = "7日継続率が10ポイント上がる";
  private static final String VERIFICATION_RESULT = "7日継続率は12ポイント上がった";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  @Mock private VerifyHypothesisCommandService verifyHypothesisCommandService;
  @Mock private HypothesisVerificationQueryService hypothesisVerificationQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new HypothesisVerificationCommandController(
                    verifyHypothesisCommandService, hypothesisVerificationQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** JSON の文字列値として引用符で囲む。 */
  private static String quoted(String value) {
    return "\"" + value + "\"";
  }

  /** 正しい本文の項目（値は JSON のトークン）。検証結果は任意のため含めない。テストごとに項目を差し替え・削除して使う。 */
  private static Map<String, String> validFields() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("actorEmployeeId", quoted(String.valueOf(ACTOR_ID.value())));
    fields.put("hypothesisName", quoted(HYPOTHESIS_NAME));
    fields.put("hypothesisContent", quoted(HYPOTHESIS_CONTENT));
    fields.put("expectedResult", quoted(EXPECTED_RESULT));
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

  private MvcResult post(String releasePlanId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/release-plans/" + releasePlanId + "/hypothesis-verifications")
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

  private static HypothesisVerification recorded(
      String hypothesisName,
      String hypothesisContent,
      String expectedResult,
      @Nullable String verificationResult) {
    return HypothesisVerification.record(
        VERIFICATION_ID,
        RELEASE_PLAN_ID,
        hypothesisName,
        hypothesisContent,
        expectedResult,
        verificationResult,
        ACTOR_ID,
        CREATED_AT);
  }

  private static HypothesisVerification recorded(@Nullable String verificationResult) {
    return recorded(HYPOTHESIS_NAME, HYPOTHESIS_CONTENT, EXPECTED_RESULT, verificationResult);
  }

  /** サービスが仮説検証を登録し、登録した仮説検証を参照できる状態にする。 */
  private void givenRecorded(HypothesisVerification verification) {
    when(verifyHypothesisCommandService.execute(any())).thenReturn(VERIFICATION_ID);
    when(hypothesisVerificationQueryService.findById(VERIFICATION_ID))
        .thenReturn(Optional.of(verification));
  }

  private VerifyHypothesisCommand executedCommand() {
    ArgumentCaptor<VerifyHypothesisCommand> captor =
        ArgumentCaptor.forClass(VerifyHypothesisCommand.class);
    verify(verifyHypothesisCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("記録できる場合（基本フロー3〜6）")
  class Success {

    @Test
    @DisplayName("検証結果なしで記録したとき、201で登録した仮説検証を返す（IDは文字列、検証結果はnull、状態は検証中のコード値）")
    void shouldReturnCreatedVerification() throws Exception {
      givenRecorded(recorded(null));

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9401");
      assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
      assertThat(JsonPath.<Object>read(json, "$.hypothesisName")).isEqualTo(HYPOTHESIS_NAME);
      assertThat(JsonPath.<Object>read(json, "$.hypothesisContent")).isEqualTo(HYPOTHESIS_CONTENT);
      assertThat(JsonPath.<Object>read(json, "$.expectedResult")).isEqualTo(EXPECTED_RESULT);
      assertThat(JsonPath.<Object>read(json, "$.verificationResult")).isNull();
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("IN_PROGRESS");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-15T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-15T10:30:00");
    }

    @Test
    @DisplayName("検証結果ありで記録したとき、201で検証結果と状態（検証完了のコード値）を返す")
    void shouldReturnCompletedVerification() throws Exception {
      givenRecorded(recorded(VERIFICATION_RESULT));

      MvcResult result = post(bodyWith("verificationResult", quoted(VERIFICATION_RESULT)));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.verificationResult"))
          .isEqualTo(VERIFICATION_RESULT);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("COMPLETED");
    }

    @Test
    @DisplayName("記録したとき、パスの計画IDと本文の操作者・仮説名・仮説内容・期待結果・検証結果をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenRecorded(recorded(VERIFICATION_RESULT));

      post(bodyWith("verificationResult", quoted(VERIFICATION_RESULT)));

      VerifyHypothesisCommand command = executedCommand();
      assertThat(command.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.hypothesisName()).isEqualTo(HYPOTHESIS_NAME);
      assertThat(command.hypothesisContent()).isEqualTo(HYPOTHESIS_CONTENT);
      assertThat(command.expectedResult()).isEqualTo(EXPECTED_RESULT);
      assertThat(command.verificationResult()).isEqualTo(VERIFICATION_RESULT);
    }

    @Test
    @DisplayName("検証結果を省略したとき、201で記録でき、コマンドの検証結果はnullになる（検証結果は任意）")
    void shouldAcceptMissingVerificationResult() throws Exception {
      givenRecorded(recorded(null));

      MvcResult missing = post(validBody());

      assertThat(missing.getResponse().getStatus()).isEqualTo(201);
      assertThat(executedCommand().verificationResult()).isNull();
    }

    @Test
    @DisplayName("検証結果を明示的にnullにしたとき、201で記録できる（検証結果は任意）")
    void shouldAcceptExplicitNullVerificationResult() throws Exception {
      givenRecorded(recorded(null));

      MvcResult explicitNull = post(bodyWith("verificationResult", "null"));

      assertThat(explicitNull.getResponse().getStatus()).isEqualTo(201);
      assertThat(executedCommand().verificationResult()).isNull();
    }

    @Test
    @DisplayName("仮説名・仮説・期待結果・検証結果が最大文字数ちょうどのとき、201で記録できる（UC 制約2、ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String name = "あ".repeat(HypothesisVerification.HYPOTHESIS_NAME_MAX_LENGTH);
      String content = "い".repeat(HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH);
      String expected = "う".repeat(HypothesisVerification.EXPECTED_RESULT_MAX_LENGTH);
      String verification = "え".repeat(HypothesisVerification.VERIFICATION_RESULT_MAX_LENGTH);
      givenRecorded(recorded(name, content, expected, verification));
      Map<String, String> fields = validFields();
      fields.put("hypothesisName", quoted(name));
      fields.put("hypothesisContent", quoted(content));
      fields.put("expectedResult", quoted(expected));
      fields.put("verificationResult", quoted(verification));

      MvcResult result = post(json(fields));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }
  }

  @Nested
  @DisplayName("必須項目の未入力・空白（代替フロー3a、UC 制約1、INF-AD-06 必須）は400で項目名を返し、サービスを呼ばない")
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
      verifyNoInteractions(verifyHypothesisCommandService);
    }

    @Test
    @DisplayName("仮説（仮説内容）を省略・null・空・空白にしたとき、400でhypothesisContentを返す（UC 制約1）")
    void shouldRejectMissingHypothesisContent() throws Exception {
      assertRejectedMissingAndBlank("hypothesisContent");
    }

    @Test
    @DisplayName("期待結果を省略・null・空・空白にしたとき、400でexpectedResultを返す（UC 制約1）")
    void shouldRejectMissingExpectedResult() throws Exception {
      assertRejectedMissingAndBlank("expectedResult");
    }

    @Test
    @DisplayName("仮説名を省略・null・空・空白にしたとき、400でhypothesisNameを返す（INF-AD-06 必須）")
    void shouldRejectMissingHypothesisName() throws Exception {
      assertRejectedMissingAndBlank("hypothesisName");
    }

    @Test
    @DisplayName("操作者IDを省略したとき、400となる")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result = post(bodyWith("actorEmployeeId", null));

      assertProblem(result, 400);
      verifyNoInteractions(verifyHypothesisCommandService);
    }
  }

  @Nested
  @DisplayName("最大文字数・ID（UC 制約2、ADR-002）は400で、サービスを呼ばない")
  class OtherBadRequest {

    @Test
    @DisplayName("仮説が1000文字を1文字超えるとき、400でhypothesisContentを返す（UC 制約2）")
    void shouldRejectTooLongHypothesisContent() throws Exception {
      MvcResult result =
          post(
              bodyWith(
                  "hypothesisContent",
                  quoted("い".repeat(HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH + 1))));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("hypothesisContent");
      verifyNoInteractions(verifyHypothesisCommandService);
    }

    @Test
    @DisplayName("仮説名・期待結果・検証結果が最大文字数を1文字超えるとき、400で項目名を返す")
    void shouldRejectTooLongOtherFields() throws Exception {
      MvcResult name =
          post(
              bodyWith(
                  "hypothesisName",
                  quoted("あ".repeat(HypothesisVerification.HYPOTHESIS_NAME_MAX_LENGTH + 1))));
      MvcResult expected =
          post(
              bodyWith(
                  "expectedResult",
                  quoted("う".repeat(HypothesisVerification.EXPECTED_RESULT_MAX_LENGTH + 1))));
      MvcResult verification =
          post(
              bodyWith(
                  "verificationResult",
                  quoted("え".repeat(HypothesisVerification.VERIFICATION_RESULT_MAX_LENGTH + 1))));

      assertProblem(name, 400);
      assertThat(detail(name)).contains("hypothesisName");
      assertProblem(expected, 400);
      assertThat(detail(expected)).contains("expectedResult");
      assertProblem(verification, 400);
      assertThat(detail(verification)).contains("verificationResult");
      verifyNoInteractions(verifyHypothesisCommandService);
    }

    @Test
    @DisplayName("計画ID・操作者IDが数値でないとき、400のproblem+jsonとなる")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult planId = post("abc", validBody());
      MvcResult actorId = post(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(planId, 400);
      assertThat(title(planId)).isEqualTo("Bad Request");
      assertProblem(actorId, 400);
      assertThat(title(actorId)).isEqualTo("Bad Request");
      verifyNoInteractions(verifyHypothesisCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post("{\"hypothesisName\":");

      assertProblem(result, 400);
      verifyNoInteractions(verifyHypothesisCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("計画が存在しないとき、404となる（INF-AD-01 と多対1）")
    void shouldReturnNotFound() throws Exception {
      when(verifyHypothesisCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Release plan not found: 9001"));

      MvcResult result = post(validBody());

      assertProblem(result, 404);
      assertThat(title(result)).isEqualTo("Not Found");
    }

    @Test
    @DisplayName("操作者がPOでも開発者でもないとき、403となる（BUC-AD-06 制約2）")
    void shouldReturnForbidden() throws Exception {
      when(verifyHypothesisCommandService.execute(any()))
          .thenThrow(
              new ReleasePlanPermissionDeniedException(
                  "Only the product owner or a developer of the product can verify a hypothesis"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
      assertThat(title(result)).isEqualTo("Forbidden");
    }

    @Test
    @DisplayName("同じ計画に同じ仮説名があるとき（IllegalStateException）、409となり、サービスのメッセージをdetailに返す（INF-AD-06 同一性）")
    void shouldReturnConflict() throws Exception {
      String message =
          "Hypothesis verification already exists: release plan 9001, hypothesis name "
              + HYPOTHESIS_NAME;
      when(verifyHypothesisCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(title(result)).isEqualTo("Conflict");
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400となる")
    void shouldReturnBadRequestForDomainRejection() throws Exception {
      when(verifyHypothesisCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Hypothesis content is required"));

      MvcResult result = post(validBody());

      assertProblem(result, 400);
    }
  }
}
