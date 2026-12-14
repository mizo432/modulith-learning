package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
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
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 利用状況確認API（POST /api/v1/usages）のテスト（UC-AD-009）。
 *
 * <p>例外の変換は既存の ReleasePlanExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。例外ハンドラーは対象のコントローラーを限定しているため、新しいコントローラーが
 * 対象に含まれていなければこのテストは失敗する。最大文字数は Usage の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UsageCommandControllerのテスト（UC-AD-009 利用状況を確認する）")
class UsageCommandControllerTest {

  private static final SnowflakeId USAGE_ID = SnowflakeId.of(9301L);
  private static final String FEATURE_NAME = "リリースノート作成";
  private static final LocalDate PERIOD_START = LocalDate.of(2026, 11, 1);
  private static final LocalDate PERIOD_END = LocalDate.of(2026, 11, 30);
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 14, 10, 1);

  /** 既存のリリース計画用の 409 メッセージ。利用状況の 409 でこの文言を返さないことを確かめる。 */
  private static final String RELEASE_PLAN_DUPLICATE_MESSAGE =
      "Release plan already exists for the same name and target version";

  @Mock private CheckUsageCommandService checkUsageCommandService;
  @Mock private UsageQueryService usageQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new UsageCommandController(checkUsageCommandService, usageQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** JSON の文字列値。null ならその項目を本文に含めない。 */
  private static String body(
      @Nullable String featureName, @Nullable String periodStart, @Nullable String periodEnd) {
    StringBuilder json = new StringBuilder("{");
    append(json, "featureName", featureName);
    append(json, "periodStart", periodStart);
    append(json, "periodEnd", periodEnd);
    return json.append("}").toString();
  }

  private static void append(StringBuilder json, String field, @Nullable String value) {
    if (value == null) {
      return;
    }
    if (json.length() > 1) {
      json.append(",");
    }
    json.append("\"").append(field).append("\":\"").append(value).append("\"");
  }

  private static String validBody() {
    return body(FEATURE_NAME, "2026-11-01", "2026-11-30");
  }

  private MvcResult post(String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/usages")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  private static Usage completedUsage(String featureName) {
    Usage usage =
        Usage.startMeasuring(USAGE_ID, featureName, PERIOD_START, PERIOD_END, CREATED_AT);
    usage.complete(1234, 56, "増加", 12.5, COMPLETED_AT);
    return usage;
  }

  /** サービスが利用状況を登録し、登録した利用状況を参照できる状態にする。 */
  private void givenChecked(Usage usage) {
    when(checkUsageCommandService.check(any())).thenReturn(USAGE_ID);
    when(usageQueryService.findById(USAGE_ID)).thenReturn(Optional.of(usage));
  }

  private CheckUsageCommand checkedCommand() {
    ArgumentCaptor<CheckUsageCommand> captor = ArgumentCaptor.forClass(CheckUsageCommand.class);
    verify(checkUsageCommandService).check(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("確認できる場合（基本フロー2〜5）")
  class Success {

    @Test
    @DisplayName("確認したとき、201で登録した利用状況の全属性を返す（IDは文字列、状態はコード値、基本フロー5）")
    void shouldReturnCreatedUsage() throws Exception {
      givenChecked(completedUsage(FEATURE_NAME));

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9301");
      assertThat(JsonPath.<Object>read(json, "$.featureName")).isEqualTo(FEATURE_NAME);
      assertThat(JsonPath.<Object>read(json, "$.periodStart")).isEqualTo("2026-11-01");
      assertThat(JsonPath.<Object>read(json, "$.periodEnd")).isEqualTo("2026-11-30");
      assertThat(JsonPath.<Object>read(json, "$.usageCount")).isEqualTo(1234);
      assertThat(JsonPath.<Object>read(json, "$.activeUserCount")).isEqualTo(56);
      assertThat(JsonPath.<Object>read(json, "$.accessTrend")).isEqualTo("増加");
      assertThat(JsonPath.<Object>read(json, "$.averageUsageMinutes")).isEqualTo(12.5);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("COMPLETED");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-14T10:00:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-14T10:01:00");
    }

    @Test
    @DisplayName("任意項目が未設定の利用状況では、利用頻度・アクティブユーザー数・アクセス傾向・平均利用時間はnullで返す")
    void shouldReturnNullOptionalValues() throws Exception {
      Usage usage =
          Usage.startMeasuring(USAGE_ID, FEATURE_NAME, PERIOD_START, PERIOD_END, CREATED_AT);
      usage.complete(null, null, null, null, COMPLETED_AT);
      givenChecked(usage);

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      Map<String, Object> json = JsonPath.read(result.getResponse().getContentAsString(), "$");
      assertThat(json.get("usageCount")).isNull();
      assertThat(json.get("activeUserCount")).isNull();
      assertThat(json.get("accessTrend")).isNull();
      assertThat(json.get("averageUsageMinutes")).isNull();
    }

    @Test
    @DisplayName("確認したとき、本文の機能名・測定期間開始・測定期間終了をコマンドに渡す（操作者は受け取らない）")
    void shouldPassRequestToCommand() throws Exception {
      givenChecked(completedUsage(FEATURE_NAME));

      post(validBody());

      CheckUsageCommand command = checkedCommand();
      assertThat(command.featureName()).isEqualTo(FEATURE_NAME);
      assertThat(command.periodStart()).isEqualTo(PERIOD_START);
      assertThat(command.periodEnd()).isEqualTo(PERIOD_END);
    }

    @Test
    @DisplayName("機能名が最大文字数ちょうどのとき、201で確認できる（ADR-002）")
    void shouldAcceptMaxLengthFeatureName() throws Exception {
      String featureName = "あ".repeat(Usage.FEATURE_NAME_MAX_LENGTH);
      givenChecked(completedUsage(featureName));

      MvcResult result = post(body(featureName, "2026-11-01", "2026-11-30"));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      assertThat(checkedCommand().featureName()).isEqualTo(featureName);
    }
  }

  @Nested
  @DisplayName("入力エラー（INF-AD-04 必須、最大文字数、日付）は400で、サービスを呼ばない")
  class BadRequest {

    @Test
    @DisplayName("機能名を省略・空白にしたとき、400で項目名を返す（機能名は必須）")
    void shouldRejectMissingFeatureName() throws Exception {
      MvcResult missing = post(body(null, "2026-11-01", "2026-11-30"));
      MvcResult blank = post(body("  ", "2026-11-01", "2026-11-30"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("featureName");
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains("featureName");
      verifyNoInteractions(checkUsageCommandService);
    }

    @Test
    @DisplayName("機能名が最大文字数を1文字超えるとき、400で項目名を返す")
    void shouldRejectTooLongFeatureName() throws Exception {
      MvcResult result =
          post(body("あ".repeat(Usage.FEATURE_NAME_MAX_LENGTH + 1), "2026-11-01", "2026-11-30"));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("featureName");
      verifyNoInteractions(checkUsageCommandService);
    }

    @Test
    @DisplayName("測定期間開始・測定期間終了を省略したとき、400で項目名を返す（測定期間は必須）")
    void shouldRejectMissingPeriod() throws Exception {
      MvcResult missingStart = post(body(FEATURE_NAME, null, "2026-11-30"));
      MvcResult missingEnd = post(body(FEATURE_NAME, "2026-11-01", null));

      assertProblem(missingStart, 400);
      assertThat(detail(missingStart)).contains("periodStart");
      assertProblem(missingEnd, 400);
      assertThat(detail(missingEnd)).contains("periodEnd");
      verifyNoInteractions(checkUsageCommandService);
    }

    @Test
    @DisplayName("測定期間が日付として読めないとき、400となる")
    void shouldRejectUnreadableDate() throws Exception {
      MvcResult invalidMonth = post(body(FEATURE_NAME, "2026-13-01", "2026-11-30"));
      MvcResult notDate = post(body(FEATURE_NAME, "2026-11-01", "来月末"));

      assertProblem(invalidMonth, 400);
      assertProblem(notDate, 400);
      verifyNoInteractions(checkUsageCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post("{\"featureName\":");

      assertProblem(result, 400);
      verifyNoInteractions(checkUsageCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("ドメインが入力を拒否したとき（測定期間の開始が終了より後など）、400となる")
    void shouldReturnBadRequestForIllegalArgument() throws Exception {
      when(checkUsageCommandService.check(any()))
          .thenThrow(new IllegalArgumentException("Period start must not be after period end"));

      MvcResult result = post(body(FEATURE_NAME, "2026-11-30", "2026-11-01"));

      assertProblem(result, 400);
    }

    @Test
    @DisplayName("同じ機能名・測定期間の利用状況がすでにあるとき、409となり、detailは利用状況の重複を示す（リリース計画の文言ではない）")
    void shouldReturnConflictForDuplicate() throws Exception {
      String message = "Usage already exists for the same feature and measurement period";
      when(checkUsageCommandService.check(any())).thenThrow(new IllegalStateException(message));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message).isNotEqualTo(RELEASE_PLAN_DUPLICATE_MESSAGE);
    }

    @Test
    @DisplayName("ES-07からの取得が失敗したとき、502となり、detailには内部の例外メッセージを含めず再試行を促す（代替フロー3a）")
    void shouldReturnBadGatewayWhenAnalyticsFails() throws Exception {
      String internalMessage = "ES-07 API connection failed: http://analytics.internal:8091";
      when(checkUsageCommandService.check(any()))
          .thenThrow(new UsageAnalyticsException(internalMessage));

      MvcResult result = post(validBody());

      assertProblem(result, 502);
      assertThat(detail(result))
          .isNotBlank()
          .doesNotContain(internalMessage)
          .doesNotContain("analytics.internal")
          // ES-04（デプロイ）の 502 の文言を流用しない
          .doesNotContain("CI/CD")
          .contains("再試行");
    }
  }
}
