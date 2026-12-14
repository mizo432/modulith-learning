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
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標定義API（POST /api/v1/release-plans/{releasePlanId}/success-metrics）のテスト（UC-AD-010）。
 *
 * <p>例外の変換は既存の ReleasePlanExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。最大文字数・目標値の桁数は ReleaseSuccessMetric の定数を基準に組み立て、数値を
 * 直書きしない（ADR-002）。目標値は正の整数（UC 制約2）で、0・負数・小数・上限の桁数を超える値は 400 にする。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleaseSuccessMetricCommandControllerのテスト（UC-AD-010 成功指標を定義する）")
class ReleaseSuccessMetricCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId METRIC_ID = SnowflakeId.of(9301L);
  private static final String NAME = "週次アクティブユーザー数";
  private static final long TARGET_VALUE = 1200L;
  private static final String MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String MEASUREMENT_FREQUENCY = "WEEKLY";
  private static final String UNIT = "人";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 30);

  @Mock private DefineReleaseSuccessMetricCommandService defineReleaseSuccessMetricCommandService;
  @Mock private UpdateReleaseSuccessMetricCommandService updateReleaseSuccessMetricCommandService;
  @Mock private ReleaseSuccessMetricQueryService releaseSuccessMetricQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new ReleaseSuccessMetricCommandController(
                    defineReleaseSuccessMetricCommandService,
                    updateReleaseSuccessMetricCommandService,
                    releaseSuccessMetricQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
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
    fields.put("name", quoted(NAME));
    fields.put("targetValue", String.valueOf(TARGET_VALUE));
    fields.put("measurementMethod", quoted(MEASUREMENT_METHOD));
    fields.put("measurementFrequency", quoted(MEASUREMENT_FREQUENCY));
    fields.put("unit", quoted(UNIT));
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
                    "/api/v1/release-plans/" + releasePlanId + "/success-metrics")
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

  private static ReleaseSuccessMetric definedMetric(
      String name, long targetValue, String measurementMethod, String frequency, String unit) {
    return ReleaseSuccessMetric.define(
        METRIC_ID,
        RELEASE_PLAN_ID,
        name,
        targetValue,
        measurementMethod,
        frequency,
        unit,
        ACTOR_ID,
        CREATED_AT);
  }

  private static ReleaseSuccessMetric definedMetric() {
    return definedMetric(NAME, TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT);
  }

  /** サービスが成功指標を登録し、登録した成功指標を参照できる状態にする。 */
  private void givenDefined(ReleaseSuccessMetric metric) {
    when(defineReleaseSuccessMetricCommandService.execute(any())).thenReturn(METRIC_ID);
    when(releaseSuccessMetricQueryService.findById(METRIC_ID)).thenReturn(Optional.of(metric));
  }

  private DefineReleaseSuccessMetricCommand executedCommand() {
    ArgumentCaptor<DefineReleaseSuccessMetricCommand> captor =
        ArgumentCaptor.forClass(DefineReleaseSuccessMetricCommand.class);
    verify(defineReleaseSuccessMetricCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("定義できる場合（基本フロー3〜6）")
  class Success {

    @Test
    @DisplayName("定義したとき、201で登録した成功指標を返す（IDは文字列、状態は定義済のコード値）")
    void shouldReturnCreatedMetric() throws Exception {
      givenDefined(definedMetric());

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9301");
      assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
      assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo(NAME);
      assertThat(JsonPath.<Number>read(json, "$.targetValue").longValue()).isEqualTo(TARGET_VALUE);
      assertThat(JsonPath.<Object>read(json, "$.measurementMethod")).isEqualTo(MEASUREMENT_METHOD);
      assertThat(JsonPath.<Object>read(json, "$.measurementFrequency"))
          .isEqualTo(MEASUREMENT_FREQUENCY);
      assertThat(JsonPath.<Object>read(json, "$.unit")).isEqualTo(UNIT);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEFINED");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-14T10:30:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-14T10:30:00");
    }

    @Test
    @DisplayName("定義したとき、パスの計画IDと本文の操作者・指標名・目標値・測定方法・測定頻度・単位をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenDefined(definedMetric());

      post(validBody());

      DefineReleaseSuccessMetricCommand command = executedCommand();
      assertThat(command.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.name()).isEqualTo(NAME);
      assertThat(command.targetValue()).isEqualTo(TARGET_VALUE);
      assertThat(command.measurementMethod()).isEqualTo(MEASUREMENT_METHOD);
      assertThat(command.measurementFrequency()).isEqualTo(MEASUREMENT_FREQUENCY);
      assertThat(command.unit()).isEqualTo(UNIT);
    }

    @Test
    @DisplayName("目標値が1（正の整数の最小値）のとき、201で定義でき、コマンドの目標値は1になる（UC 制約2）")
    void shouldAcceptTargetValueOne() throws Exception {
      givenDefined(definedMetric(NAME, 1L, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT));

      MvcResult result = post(bodyWith("targetValue", "1"));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      assertThat(executedCommand().targetValue()).isEqualTo(1L);
    }

    @Test
    @DisplayName("目標値が上限の桁数ちょうどのとき、201で定義でき、値は丸められずにコマンドへ渡る（ADR-002）")
    void shouldAcceptMaxDigitsTargetValue() throws Exception {
      String maxDigits = "9".repeat(ReleaseSuccessMetric.TARGET_VALUE_MAX_DIGITS);
      long expected = Long.parseLong(maxDigits);
      givenDefined(
          definedMetric(NAME, expected, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT));

      MvcResult result = post(bodyWith("targetValue", maxDigits));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      assertThat(executedCommand().targetValue()).isEqualTo(expected);
    }

    @Test
    @DisplayName("指標名・測定方法・単位・測定頻度が最大文字数ちょうどのとき、201で定義できる（ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String name = "あ".repeat(ReleaseSuccessMetric.NAME_MAX_LENGTH);
      String method = "い".repeat(ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH);
      String unit = "う".repeat(ReleaseSuccessMetric.UNIT_MAX_LENGTH);
      String frequency = "A".repeat(ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH);
      givenDefined(definedMetric(name, TARGET_VALUE, method, frequency, unit));
      Map<String, String> fields = validFields();
      fields.put("name", quoted(name));
      fields.put("measurementMethod", quoted(method));
      fields.put("unit", quoted(unit));
      fields.put("measurementFrequency", quoted(frequency));

      MvcResult result = post(json(fields));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }
  }

  @Nested
  @DisplayName("必須項目の未入力・空白（代替フロー3a、UC 制約1、BUC-AD-05 制約1、INF-AD-05 必須）は400で項目名を返し、サービスを呼ばない")
  class RequiredFields {

    private void assertRejectedMissingAndBlank(String field) throws Exception {
      MvcResult missing = post(bodyWith(field, null));
      MvcResult empty = post(bodyWith(field, quoted("")));
      MvcResult blank = post(bodyWith(field, quoted("  ")));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains(field);
      assertProblem(empty, 400);
      assertThat(detail(empty)).contains(field);
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains(field);
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("測定方法を省略・空・空白にしたとき、400でmeasurementMethodを返す（UC 制約1）")
    void shouldRejectMissingMeasurementMethod() throws Exception {
      assertRejectedMissingAndBlank("measurementMethod");
    }

    @Test
    @DisplayName("測定頻度を省略・空・空白にしたとき、400でmeasurementFrequencyを返す（BUC-AD-05 制約1）")
    void shouldRejectMissingMeasurementFrequency() throws Exception {
      assertRejectedMissingAndBlank("measurementFrequency");
    }

    @Test
    @DisplayName("指標名を省略・空・空白にしたとき、400でnameを返す（INF-AD-05 必須）")
    void shouldRejectMissingName() throws Exception {
      assertRejectedMissingAndBlank("name");
    }

    @Test
    @DisplayName("単位を省略・空・空白にしたとき、400でunitを返す（INF-AD-05 必須）")
    void shouldRejectMissingUnit() throws Exception {
      assertRejectedMissingAndBlank("unit");
    }

    @Test
    @DisplayName("目標値を省略・nullにしたとき、400でtargetValueを返す（UC 制約1）")
    void shouldRejectMissingTargetValue() throws Exception {
      MvcResult missing = post(bodyWith("targetValue", null));
      MvcResult explicitNull = post(bodyWith("targetValue", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("targetValue");
      assertProblem(explicitNull, 400);
      assertThat(detail(explicitNull)).contains("targetValue");
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("操作者IDを省略したとき、400となる")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result = post(bodyWith("actorEmployeeId", null));

      assertProblem(result, 400);
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }
  }

  @Nested
  @DisplayName("目標値は正の整数（UC 制約2）。それ以外は400でtargetValueを返し、サービスを呼ばない")
  class TargetValue {

    private void assertRejectedTargetValue(String token) throws Exception {
      MvcResult result = post(bodyWith("targetValue", token));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("targetValue");
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("目標値が0のとき、400となる")
    void shouldRejectZero() throws Exception {
      assertRejectedTargetValue("0");
    }

    @Test
    @DisplayName("目標値が負数のとき、400となる")
    void shouldRejectNegative() throws Exception {
      assertRejectedTargetValue("-1");
    }

    @Test
    @DisplayName("目標値が小数（1.5）のとき、整数に丸めて受け付けず400となる")
    void shouldRejectFraction() throws Exception {
      assertRejectedTargetValue("1.5");
    }

    @Test
    @DisplayName("目標値が0と1の間の小数（0.5）のとき、400となる")
    void shouldRejectFractionBelowOne() throws Exception {
      assertRejectedTargetValue("0.5");
    }

    @Test
    @DisplayName("目標値が上限の桁数を1桁超えるとき、400となる（ADR-002）")
    void shouldRejectTooManyDigits() throws Exception {
      assertRejectedTargetValue("9".repeat(ReleaseSuccessMetric.TARGET_VALUE_MAX_DIGITS + 1));
    }

    @Test
    @DisplayName("目標値が数値として読めない文字列のとき、400となる")
    void shouldRejectNonNumeric() throws Exception {
      MvcResult result = post(bodyWith("targetValue", quoted("たくさん")));

      assertProblem(result, 400);
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }
  }

  @Nested
  @DisplayName("最大文字数・形式・ID（ADR-002、ADR-004）は400で、サービスを呼ばない")
  class OtherBadRequest {

    @Test
    @DisplayName("指標名・測定方法・単位・測定頻度が最大文字数を1文字超えるとき、400で項目名を返す")
    void shouldRejectTooLongFields() throws Exception {
      MvcResult name =
          post(
              bodyWith("name", quoted("あ".repeat(ReleaseSuccessMetric.NAME_MAX_LENGTH + 1))));
      MvcResult method =
          post(
              bodyWith(
                  "measurementMethod",
                  quoted("い".repeat(ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH + 1))));
      MvcResult unit =
          post(
              bodyWith("unit", quoted("う".repeat(ReleaseSuccessMetric.UNIT_MAX_LENGTH + 1))));
      MvcResult frequency =
          post(
              bodyWith(
                  "measurementFrequency",
                  quoted("A".repeat(ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH + 1))));

      assertProblem(name, 400);
      assertThat(detail(name)).contains("name");
      assertProblem(method, 400);
      assertThat(detail(method)).contains("measurementMethod");
      assertProblem(unit, 400);
      assertThat(detail(unit)).contains("unit");
      assertProblem(frequency, 400);
      assertThat(detail(frequency)).contains("measurementFrequency");
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("測定頻度が英大文字とアンダースコア以外（小文字・記号・日本語ラベル）を含むとき、400でmeasurementFrequencyを返す（ADR-004）")
    void shouldRejectNonCodeFrequency() throws Exception {
      MvcResult lower = post(bodyWith("measurementFrequency", quoted("weekly")));
      MvcResult symbol = post(bodyWith("measurementFrequency", quoted("WEEK-LY")));
      MvcResult label = post(bodyWith("measurementFrequency", quoted("週次")));

      assertProblem(lower, 400);
      assertThat(detail(lower)).contains("measurementFrequency");
      assertProblem(symbol, 400);
      assertThat(detail(symbol)).contains("measurementFrequency");
      assertProblem(label, 400);
      assertThat(detail(label)).contains("measurementFrequency");
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("計画ID・操作者IDが数値でないとき、400となる")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult planId = post("abc", validBody());
      MvcResult actorId = post(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(planId, 400);
      assertProblem(actorId, 400);
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post("{\"name\":");

      assertProblem(result, 400);
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("計画が存在しないとき、404となる（前置条件）")
    void shouldReturnNotFound() throws Exception {
      when(defineReleaseSuccessMetricCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Release plan not found: 9001"));

      MvcResult result = post(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者がPOでないとき、403となる（BUC-AD-05 制約2）")
    void shouldReturnForbidden() throws Exception {
      when(defineReleaseSuccessMetricCommandService.execute(any()))
          .thenThrow(
              new ReleasePlanPermissionDeniedException(
                  "Only the product owner of the product can define a success metric"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("同じ計画に同じ指標名があるとき（IllegalStateException）、409となり、サービスのメッセージをdetailに返す（INF-AD-05 同一性）")
    void shouldReturnConflict() throws Exception {
      String message = "Success metric already exists: release plan 9001, name " + NAME;
      when(defineReleaseSuccessMetricCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400となる")
    void shouldReturnBadRequestForDomainRejection() throws Exception {
      when(defineReleaseSuccessMetricCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Measurement method is required"));

      MvcResult result = post(validBody());

      assertProblem(result, 400);
    }
  }
}
