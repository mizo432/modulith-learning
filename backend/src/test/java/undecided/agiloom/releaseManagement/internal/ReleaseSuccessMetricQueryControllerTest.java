package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標の参照系API（UC-AD-012 成功指標を参照する）のテスト。
 *
 * <p>例外ハンドラ（{@link ReleasePlanExceptionHandler}）を組み込み、404・400 が RFC 9457（Problem Details）になることを確かめる。
 * 例外ハンドラは対象のコントローラーを限定しているため、新しいコントローラーが対象に含まれていなければこのテストは失敗する。
 * 操作者を指定せずに参照できること（役割で絞り込まないこと、UC-AD-012 関連アクター・制約1）も、要求に操作者を含めずに確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleaseSuccessMetricQueryControllerのテスト（UC-AD-012 成功指標を参照する）")
class ReleaseSuccessMetricQueryControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(9002L);
  private static final SnowflakeId CREATOR_A_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId CREATOR_B_ID = SnowflakeId.of(8004L);
  private static final SnowflakeId DEFINED_ID = SnowflakeId.of(9301L);
  private static final SnowflakeId MEASURING_ID = SnowflakeId.of(9302L);
  private static final SnowflakeId ACHIEVED_ID = SnowflakeId.of(9303L);
  private static final SnowflakeId NOT_ACHIEVED_ID = SnowflakeId.of(9304L);

  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 14, 15, 30);

  @Mock private ReleaseSuccessMetricQueryService releaseSuccessMetricQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new ReleaseSuccessMetricQueryController(releaseSuccessMetricQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  private static ReleaseSuccessMetric metric(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String name,
      long targetValue,
      SnowflakeId createdBy,
      ReleaseSuccessMetricStatus status) {
    ReleaseSuccessMetric metric =
        ReleaseSuccessMetric.define(
            id,
            releasePlanId,
            name,
            targetValue,
            "アクセスログから週ごとの一意なユーザー数を数える",
            "WEEKLY",
            "人",
            createdBy,
            CREATED_AT);
    // 定義済以外の状態を作る操作は UC-AD-012 の範囲外のため、状態だけを直接設定する
    ReflectionTestUtils.setField(metric, "status", status);
    return metric;
  }

  private static ReleaseSuccessMetric defined() {
    return metric(
        DEFINED_ID, PLAN_A_ID, "週次アクティブユーザー数", 1200L, CREATOR_A_ID, ReleaseSuccessMetricStatus.DEFINED);
  }

  private static ReleaseSuccessMetric measuring() {
    return metric(
        MEASURING_ID, PLAN_B_ID, "解約率", 3L, CREATOR_B_ID, ReleaseSuccessMetricStatus.MEASURING);
  }

  private static ReleaseSuccessMetric achieved() {
    return metric(
        ACHIEVED_ID, PLAN_A_ID, "有料会員数", 500L, CREATOR_A_ID, ReleaseSuccessMetricStatus.ACHIEVED);
  }

  private static ReleaseSuccessMetric notAchieved() {
    return metric(
        NOT_ACHIEVED_ID,
        PLAN_B_ID,
        "平均応答時間",
        200L,
        CREATOR_B_ID,
        ReleaseSuccessMetricStatus.NOT_ACHIEVED);
  }

  /** 目標値・測定方法・測定頻度を更新し、更新日時が作成日時と異なる成功指標。 */
  private static ReleaseSuccessMetric updatedMeasuring() {
    ReleaseSuccessMetric metric = measuring();
    metric.update(5L, "請求システムの月次解約レポートの値を使う", "MONTHLY", UPDATED_AT);
    return metric;
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static void assertProblem(MvcResult result, int status, String title)
      throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.title"))
        .isEqualTo(title);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、操作者を指定しなくても200で、サービスが返した4つの状態の成功指標をその順のまま返す")
  void shouldListMetricsInServiceOrder() throws Exception {
    // サービスが返す順と ID の大小を揃えず、コントローラが並べ替えたり状態で絞ったりしないことを確かめる
    when(releaseSuccessMetricQueryService.findAll())
        .thenReturn(List.of(notAchieved(), defined(), achieved(), measuring()));

    MvcResult result = get("/api/v1/release-success-metrics");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$[*].id"))
        .containsExactly("9304", "9301", "9303", "9302");
    assertThat(JsonPath.<List<Object>>read(json, "$[*].status"))
        .containsExactly(
            ReleaseSuccessMetricStatus.NOT_ACHIEVED.name(),
            ReleaseSuccessMetricStatus.DEFINED.name(),
            ReleaseSuccessMetricStatus.ACHIEVED.name(),
            ReleaseSuccessMetricStatus.MEASURING.name());
  }

  @Test
  @DisplayName("一覧の各要素は、成功指標の全属性と計画のIDを持ち（IDと作成者は文字列、目標値は数値）、推移として状態・作成日時・更新日時を返す")
  void shouldListAllAttributesOfEachMetric() throws Exception {
    when(releaseSuccessMetricQueryService.findAll())
        .thenReturn(List.of(updatedMeasuring(), defined()));

    MvcResult result = get("/api/v1/release-success-metrics");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$[0].id")).isEqualTo("9302");
    assertThat(JsonPath.<Object>read(json, "$[0].releasePlanId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$[0].name")).isEqualTo("解約率");
    assertThat(JsonPath.<Number>read(json, "$[0].targetValue").longValue()).isEqualTo(5L);
    assertThat(JsonPath.<Object>read(json, "$[0].measurementMethod"))
        .isEqualTo("請求システムの月次解約レポートの値を使う");
    assertThat(JsonPath.<Object>read(json, "$[0].measurementFrequency")).isEqualTo("MONTHLY");
    assertThat(JsonPath.<Object>read(json, "$[0].unit")).isEqualTo("人");
    assertThat(JsonPath.<Object>read(json, "$[0].status"))
        .isEqualTo(ReleaseSuccessMetricStatus.MEASURING.name());
    assertThat(JsonPath.<Object>read(json, "$[0].createdBy")).isEqualTo("8004");
    assertThat(JsonPath.<Object>read(json, "$[0].createdAt")).isEqualTo("2026-12-14T10:00:00");
    assertThat(JsonPath.<Object>read(json, "$[0].updatedAt")).isEqualTo("2026-12-14T15:30:00");
    assertThat(JsonPath.<Object>read(json, "$[1].id")).isEqualTo("9301");
    assertThat(JsonPath.<Object>read(json, "$[1].status"))
        .isEqualTo(ReleaseSuccessMetricStatus.DEFINED.name());
    assertThat(JsonPath.<Object>read(json, "$[1].updatedAt")).isEqualTo("2026-12-14T10:00:00");
  }

  @Test
  @DisplayName("成功指標が1件もないとき、一覧は200で空の配列を返す")
  void shouldReturnEmptyListWhenNoMetrics() throws Exception {
    when(releaseSuccessMetricQueryService.findAll()).thenReturn(List.of());

    MvcResult result = get("/api/v1/release-success-metrics");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだ成功指標を計画のIDと成功指標のIDで参照すると、操作者を指定しなくても200でその1件の全属性を返す（IDは文字列）")
  void shouldReturnSelectedMetric() throws Exception {
    when(releaseSuccessMetricQueryService.getByReleasePlanIdAndId(PLAN_B_ID, MEASURING_ID))
        .thenReturn(updatedMeasuring());

    MvcResult result = get("/api/v1/release-plans/9002/success-metrics/9302");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9302");
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo("解約率");
    assertThat(JsonPath.<Number>read(json, "$.targetValue").longValue()).isEqualTo(5L);
    assertThat(JsonPath.<Object>read(json, "$.measurementMethod"))
        .isEqualTo("請求システムの月次解約レポートの値を使う");
    assertThat(JsonPath.<Object>read(json, "$.measurementFrequency")).isEqualTo("MONTHLY");
    assertThat(JsonPath.<Object>read(json, "$.unit")).isEqualTo("人");
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(ReleaseSuccessMetricStatus.MEASURING.name());
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8004");
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-14T10:00:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-14T15:30:00");
  }

  @Test
  @DisplayName("成功指標が計画に存在しない（別の計画に属する場合を含む）とき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenMetricMissing() throws Exception {
    when(releaseSuccessMetricQueryService.getByReleasePlanIdAndId(PLAN_A_ID, MEASURING_ID))
        .thenThrow(NotFoundExceptions.successMetricOf(PLAN_A_ID, MEASURING_ID));

    MvcResult result = get("/api/v1/release-plans/9001/success-metrics/9302");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.successMetricOf(PLAN_A_ID, MEASURING_ID).getMessage());
  }

  @Test
  @DisplayName("リリース計画が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenPlanMissing() throws Exception {
    when(releaseSuccessMetricQueryService.getByReleasePlanIdAndId(PLAN_A_ID, DEFINED_ID))
        .thenThrow(NotFoundExceptions.releasePlan(PLAN_A_ID));

    MvcResult result = get("/api/v1/release-plans/9001/success-metrics/9301");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.releasePlan(PLAN_A_ID).getMessage());
  }

  @Test
  @DisplayName("リリース計画のIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenPlanIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/release-plans/abc/success-metrics/9301");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(releaseSuccessMetricQueryService);
  }

  @Test
  @DisplayName("成功指標のIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenMetricIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/release-plans/9001/success-metrics/abc");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(releaseSuccessMetricQueryService);
  }
}
