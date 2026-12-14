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
 * 成功指標更新API（PUT /api/v1/release-plans/{releasePlanId}/success-metrics/{successMetricId}）のテスト（UC-AD-011）。
 *
 * <p>例外の変換は既存の ReleasePlanExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。最大文字数・目標値の桁数は ReleaseSuccessMetric の定数を基準に組み立て、数値を
 * 直書きしない（ADR-002）。目標値は正の整数（UC 制約2）で、0・負数・小数・上限の桁数を超える値は 400 にする。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleaseSuccessMetricCommandControllerのテスト（UC-AD-011 成功指標を更新する）")
class UpdateReleaseSuccessMetricControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId METRIC_CREATED_BY = SnowflakeId.of(7501L);
  private static final SnowflakeId METRIC_ID = SnowflakeId.of(9301L);
  private static final String NAME = "週次アクティブユーザー数";
  private static final String UNIT = "人";
  private static final long OLD_TARGET_VALUE = 1200L;
  private static final String OLD_MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String OLD_MEASUREMENT_FREQUENCY = "WEEKLY";
  private static final long TARGET_VALUE = 1500L;
  private static final String MEASUREMENT_METHOD = "製品分析ツールの週次レポートの値を使う";
  private static final String MEASUREMENT_FREQUENCY = "EVERY_SPRINT";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 10, 9, 0);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 14, 10, 30);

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
    fields.put("targetValue", String.valueOf(TARGET_VALUE));
    fields.put("measurementMethod", quoted(MEASUREMENT_METHOD));
    fields.put("measurementFrequency", quoted(MEASUREMENT_FREQUENCY));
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

  private MvcResult put(String releasePlanId, String successMetricId, String body)
      throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.put(
                    "/api/v1/release-plans/"
                        + releasePlanId
                        + "/success-metrics/"
                        + successMetricId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult put(String body) throws Exception {
    return put(
        String.valueOf(RELEASE_PLAN_ID.value()), String.valueOf(METRIC_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  /** 更新後の成功指標（サービスが保存し、参照サービスが読み直す想定の値）。 */
  private static ReleaseSuccessMetric updatedMetric(
      long targetValue, String measurementMethod, String measurementFrequency) {
    ReleaseSuccessMetric metric =
        ReleaseSuccessMetric.define(
            METRIC_ID,
            RELEASE_PLAN_ID,
            NAME,
            OLD_TARGET_VALUE,
            OLD_MEASUREMENT_METHOD,
            OLD_MEASUREMENT_FREQUENCY,
            UNIT,
            METRIC_CREATED_BY,
            CREATED_AT);
    metric.update(targetValue, measurementMethod, measurementFrequency, UPDATED_AT);
    return metric;
  }

  private static ReleaseSuccessMetric updatedMetric() {
    return updatedMetric(TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY);
  }

  /** サービスが成功指標を更新し、更新後の成功指標を参照できる状態にする。 */
  private void givenUpdated(ReleaseSuccessMetric metric) {
    when(updateReleaseSuccessMetricCommandService.execute(any())).thenReturn(METRIC_ID);
    when(releaseSuccessMetricQueryService.findById(METRIC_ID)).thenReturn(Optional.of(metric));
  }

  private UpdateReleaseSuccessMetricCommand executedCommand() {
    ArgumentCaptor<UpdateReleaseSuccessMetricCommand> captor =
        ArgumentCaptor.forClass(UpdateReleaseSuccessMetricCommand.class);
    verify(updateReleaseSuccessMetricCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("更新できる場合（基本フロー4〜6）")
  class Success {

    @Test
    @DisplayName("更新したとき、200で更新後の成功指標を返す（IDは文字列、指標名・単位・作成者・作成日時は元のまま）")
    void shouldReturnUpdatedMetric() throws Exception {
      givenUpdated(updatedMetric());

      MvcResult result = put(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9301");
      assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("7501");
      assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo(NAME);
      assertThat(JsonPath.<Object>read(json, "$.unit")).isEqualTo(UNIT);
      assertThat(JsonPath.<Number>read(json, "$.targetValue").longValue()).isEqualTo(TARGET_VALUE);
      assertThat(JsonPath.<Object>read(json, "$.measurementMethod")).isEqualTo(MEASUREMENT_METHOD);
      assertThat(JsonPath.<Object>read(json, "$.measurementFrequency"))
          .isEqualTo(MEASUREMENT_FREQUENCY);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DEFINED");
      assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-10T09:00:00");
      assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-14T10:30:00");
      verifyNoInteractions(defineReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("更新したとき、パスの計画ID・指標IDと本文の操作者・目標値・測定方法・測定頻度をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenUpdated(updatedMetric());

      put(validBody());

      UpdateReleaseSuccessMetricCommand command = executedCommand();
      assertThat(command.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(command.successMetricId()).isEqualTo(METRIC_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.targetValue()).isEqualTo(TARGET_VALUE);
      assertThat(command.measurementMethod()).isEqualTo(MEASUREMENT_METHOD);
      assertThat(command.measurementFrequency()).isEqualTo(MEASUREMENT_FREQUENCY);
    }

    @Test
    @DisplayName("目標値が1（正の整数の最小値）のとき、200で更新でき、コマンドの目標値は1になる（UC 制約2）")
    void shouldAcceptTargetValueOne() throws Exception {
      givenUpdated(updatedMetric(1L, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY));

      MvcResult result = put(bodyWith("targetValue", "1"));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().targetValue()).isEqualTo(1L);
    }

    @Test
    @DisplayName("目標値が上限の桁数ちょうどのとき、200で更新でき、値は丸められずにコマンドへ渡る（ADR-002）")
    void shouldAcceptMaxDigitsTargetValue() throws Exception {
      String maxDigits = "9".repeat(ReleaseSuccessMetric.TARGET_VALUE_MAX_DIGITS);
      long expected = Long.parseLong(maxDigits);
      givenUpdated(updatedMetric(expected, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY));

      MvcResult result = put(bodyWith("targetValue", maxDigits));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().targetValue()).isEqualTo(expected);
    }

    @Test
    @DisplayName("測定方法・測定頻度が最大文字数ちょうどのとき、200で更新できる（ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String method = "い".repeat(ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH);
      String frequency = "A".repeat(ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH);
      givenUpdated(updatedMetric(TARGET_VALUE, method, frequency));
      Map<String, String> fields = validFields();
      fields.put("measurementMethod", quoted(method));
      fields.put("measurementFrequency", quoted(frequency));

      MvcResult result = put(json(fields));

      assertThat(result.getResponse().getStatus()).isEqualTo(200);
      assertThat(executedCommand().measurementMethod()).isEqualTo(method);
    }
  }

  @Nested
  @DisplayName("必須項目の未入力・空白（代替フロー4a、UC 制約1、BUC-AD-05 制約1）は400で項目名を返し、サービスを呼ばない")
  class RequiredFields {

    private void assertRejectedMissingAndBlank(String field) throws Exception {
      MvcResult missing = put(bodyWith(field, null));
      MvcResult empty = put(bodyWith(field, quoted("")));
      MvcResult blank = put(bodyWith(field, quoted("  ")));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains(field);
      assertProblem(empty, 400);
      assertThat(detail(empty)).contains(field);
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains(field);
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("測定方法を省略・空・空白にしたとき、400でmeasurementMethodを返す（UC 制約1）")
    void shouldRejectMissingMeasurementMethod() throws Exception {
      assertRejectedMissingAndBlank("measurementMethod");
    }

    @Test
    @DisplayName("測定頻度を省略・空・空白にしたとき、400でmeasurementFrequencyを返す（BUC-AD-05 制約1、U3）")
    void shouldRejectMissingMeasurementFrequency() throws Exception {
      assertRejectedMissingAndBlank("measurementFrequency");
    }

    @Test
    @DisplayName("目標値を省略・nullにしたとき、400でtargetValueを返す（UC 制約1）")
    void shouldRejectMissingTargetValue() throws Exception {
      MvcResult missing = put(bodyWith("targetValue", null));
      MvcResult explicitNull = put(bodyWith("targetValue", "null"));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("targetValue");
      assertProblem(explicitNull, 400);
      assertThat(detail(explicitNull)).contains("targetValue");
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("操作者IDを省略・空白にしたとき、400となる")
    void shouldRejectMissingActor() throws Exception {
      MvcResult missing = put(bodyWith("actorEmployeeId", null));
      MvcResult blank = put(bodyWith("actorEmployeeId", quoted(" ")));

      assertProblem(missing, 400);
      assertProblem(blank, 400);
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }
  }

  @Nested
  @DisplayName("目標値は正の整数（UC 制約2）。それ以外は400でtargetValueを返し、サービスを呼ばない")
  class TargetValue {

    private void assertRejectedTargetValue(String token) throws Exception {
      MvcResult result = put(bodyWith("targetValue", token));

      assertProblem(result, 400);
      assertThat(detail(result)).contains("targetValue");
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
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
      MvcResult result = put(bodyWith("targetValue", quoted("たくさん")));

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }
  }

  @Nested
  @DisplayName("最大文字数・形式・ID（ADR-002、ADR-004）は400で、サービスを呼ばない")
  class OtherBadRequest {

    @Test
    @DisplayName("測定方法・測定頻度が最大文字数を1文字超えるとき、400で項目名を返す")
    void shouldRejectTooLongFields() throws Exception {
      MvcResult method =
          put(
              bodyWith(
                  "measurementMethod",
                  quoted("い".repeat(ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH + 1))));
      MvcResult frequency =
          put(
              bodyWith(
                  "measurementFrequency",
                  quoted("A".repeat(ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH + 1))));

      assertProblem(method, 400);
      assertThat(detail(method)).contains("measurementMethod");
      assertProblem(frequency, 400);
      assertThat(detail(frequency)).contains("measurementFrequency");
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("測定頻度が英大文字とアンダースコア以外（小文字・記号・日本語ラベル）を含むとき、400でmeasurementFrequencyを返す（ADR-004）")
    void shouldRejectNonCodeFrequency() throws Exception {
      MvcResult lower = put(bodyWith("measurementFrequency", quoted("weekly")));
      MvcResult symbol = put(bodyWith("measurementFrequency", quoted("WEEK-LY")));
      MvcResult label = put(bodyWith("measurementFrequency", quoted("週次")));

      assertProblem(lower, 400);
      assertThat(detail(lower)).contains("measurementFrequency");
      assertProblem(symbol, 400);
      assertThat(detail(symbol)).contains("measurementFrequency");
      assertProblem(label, 400);
      assertThat(detail(label)).contains("measurementFrequency");
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("計画IDが数値でないとき、400となる")
    void shouldRejectNonNumericReleasePlanId() throws Exception {
      MvcResult result = put("abc", String.valueOf(METRIC_ID.value()), validBody());

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("成功指標IDが数値でないとき、400となる")
    void shouldRejectNonNumericSuccessMetricId() throws Exception {
      MvcResult result = put(String.valueOf(RELEASE_PLAN_ID.value()), "xyz", validBody());

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("操作者IDが数値でないとき、400となる")
    void shouldRejectNonNumericActorId() throws Exception {
      MvcResult result = put(bodyWith("actorEmployeeId", quoted("xyz")));

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = put("{\"targetValue\":");

      assertProblem(result, 400);
      verifyNoInteractions(updateReleaseSuccessMetricCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("計画・成功指標が存在しないとき、404となる（前置条件2）")
    void shouldReturnNotFound() throws Exception {
      when(updateReleaseSuccessMetricCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Success metric not found: 9301"));

      MvcResult result = put(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者がPOでないとき、403となる（BUC-AD-05 制約2）")
    void shouldReturnForbidden() throws Exception {
      when(updateReleaseSuccessMetricCommandService.execute(any()))
          .thenThrow(
              new ReleasePlanPermissionDeniedException(
                  "Only the product owner of the product can update a success metric"));

      MvcResult result = put(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("終端状態（達成）の指標・同時の更新（IllegalStateException）は409となり、サービスのメッセージをdetailに返す")
    void shouldReturnConflict() throws Exception {
      String message = "Success metric is achieved and cannot be updated: 9301";
      when(updateReleaseSuccessMetricCommandService.execute(any()))
          .thenThrow(new IllegalStateException(message));

      MvcResult result = put(validBody());

      assertProblem(result, 409);
      assertThat(detail(result)).isEqualTo(message);
    }

    @Test
    @DisplayName("ドメインが入力を拒否したとき（IllegalArgumentException）、400となる")
    void shouldReturnBadRequestForDomainRejection() throws Exception {
      when(updateReleaseSuccessMetricCommandService.execute(any()))
          .thenThrow(new IllegalArgumentException("Measurement method is required"));

      MvcResult result = put(validBody());

      assertProblem(result, 400);
    }
  }
}
