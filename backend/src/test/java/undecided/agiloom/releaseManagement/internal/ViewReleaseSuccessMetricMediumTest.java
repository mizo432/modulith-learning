package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricDefined;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricStatus;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標の参照（UC-AD-012）の統合テスト。
 *
 * <p>releases に保存した計画と release_success_metrics に保存した成功指標を、参照 API（一覧・詳細）から実 DB を通して確かめる。
 * 参照は UC-AD-012 の関連アクター（ACT-01・ACT-02・ACT-05）の全員に許すため、計画は productDiscovery に存在しないプロダクト ID
 * （PO も開発者もいない）で作り、操作者を指定せずに参照できることを確かめる。参照は状態を変えず、イベントも発行しない（UC-AD-012
 * 関連イベント「-」）ため、参照の前後で行の状態・version・更新日時が変わらないことと、EVT-AD-007・EVT-AD-008 が発行されないことも
 * 確かめる。
 *
 * <p>一覧は全件を返すため、ほかのテストが残した行の影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  ViewReleaseSuccessMetricMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("成功指標の参照の統合テスト（UC-AD-012）")
class ViewReleaseSuccessMetricMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ReleaseSuccessMetricEventRecorder releaseSuccessMetricEventRecorder() {
      return new ReleaseSuccessMetricEventRecorder();
    }
  }

  static class ReleaseSuccessMetricEventRecorder {
    @EventListener
    void on(ReleaseSuccessMetricDefined event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ReleaseSuccessMetricUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  // productDiscovery に存在しないプロダクト ID。参照がプロダクトでの役割を判定しないことを確かめるために使う
  private static final SnowflakeId PRODUCT_WITHOUT_TEAM_ID = SnowflakeId.of(7_785_001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7_785_101L);

  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(7_785_201L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(7_785_202L);

  private static final LocalDateTime OLDEST_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 13, 15, 0);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する。
  // 状態は 4 つとも別にし、状態で絞り込む誤りを区別する。計画も 2 つに分け、特定の計画に限る誤りを区別する
  private static final SnowflakeId OLDEST_WITH_LARGEST_ID = SnowflakeId.of(7_785_340L);
  private static final SnowflakeId OLDER_WITH_THIRD_ID = SnowflakeId.of(7_785_330L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_785_310L);
  private static final SnowflakeId NEWER_WITH_SECOND_ID = SnowflakeId.of(7_785_320L);

  private static final String MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String MEASUREMENT_FREQUENCY = "WEEKLY";
  private static final String UNIT = "人";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ReleasePlanRepository releasePlanRepository;
  @Autowired private ReleaseSuccessMetricRepository releaseSuccessMetricRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  private void savePlan(SnowflakeId id, String name, String targetVersion) {
    releasePlanRepository.save(
        ReleasePlan.plan(
            id,
            PRODUCT_WITHOUT_TEAM_ID,
            name,
            targetVersion,
            LocalDate.of(2027, 1, 15),
            null,
            CREATED_BY,
            OLDEST_AT));
    entityManager.flush();
  }

  private static ReleaseSuccessMetric defined(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String name,
      long targetValue,
      LocalDateTime createdAt) {
    return ReleaseSuccessMetric.define(
        id,
        releasePlanId,
        name,
        targetValue,
        MEASUREMENT_METHOD,
        MEASUREMENT_FREQUENCY,
        UNIT,
        CREATED_BY,
        createdAt);
  }

  /** 成功指標を保存し、参照が DB から読み直すよう永続化コンテキストを空にする。 */
  private void saveAll(ReleaseSuccessMetric... metrics) {
    for (ReleaseSuccessMetric metric : metrics) {
      releaseSuccessMetricRepository.saveAndFlush(metric);
    }
    entityManager.clear();
  }

  /**
   * 成功指標の状態を DB の行で直接書き換える。定義済以外の状態を作る操作は UC-AD-012 の範囲外のため。テストのスキーマは Hibernate が
   * 生成し、ID の列は BIGINT にならないため、計画と指標名（計画の中で一意）で行を特定する。
   */
  private void setStatusInDb(
      SnowflakeId releasePlanId, String name, ReleaseSuccessMetricStatus status) {
    jdbcTemplate.update(
        "UPDATE undecided_ag.release_success_metrics SET status = ?"
            + " WHERE release_plan_id = ? AND name = ?",
        status.name(),
        releasePlanId.value(),
        name);
    entityManager.clear();
  }

  /** 計画と指標名で特定した成功指標の行の、状態・version・更新日時を返す。 */
  private Map<String, Object> rowOf(SnowflakeId releasePlanId, String name) {
    return jdbcTemplate.queryForMap(
        "SELECT status, version, updated_at FROM undecided_ag.release_success_metrics"
            + " WHERE release_plan_id = ? AND name = ?",
        releasePlanId.value(),
        name);
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
  }

  private static String detailPath(SnowflakeId releasePlanId, SnowflakeId metricId) {
    return "/api/v1/release-plans/"
        + idString(releasePlanId)
        + "/success-metrics/"
        + idString(metricId);
  }

  /** 一覧の要素のうち、このテストで作った ID の要素だけを応答の順のまま返す。 */
  private static List<Map<String, Object>> elementsOf(MvcResult result, Set<String> ids)
      throws Exception {
    List<Map<String, Object>> elements =
        JsonPath.read(result.getResponse().getContentAsString(), "$[*]");
    return elements.stream().filter(element -> ids.contains(element.get("id"))).toList();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detailOf(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は200で、全計画の4つの状態の成功指標を絞り込まずに、作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListAllStatusesNewestFirstThenByIdDescending() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveAll(
        defined(OLDEST_WITH_LARGEST_ID, PLAN_A_ID, "週次アクティブユーザー数", 1200L, OLDEST_AT),
        defined(OLDER_WITH_THIRD_ID, PLAN_A_ID, "解約率", 3L, OLDER_AT),
        defined(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "有料会員数", 500L, NEWER_AT),
        defined(NEWER_WITH_SECOND_ID, PLAN_B_ID, "平均応答時間", 200L, NEWER_AT));
    setStatusInDb(PLAN_A_ID, "解約率", ReleaseSuccessMetricStatus.MEASURING);
    setStatusInDb(PLAN_B_ID, "有料会員数", ReleaseSuccessMetricStatus.ACHIEVED);
    setStatusInDb(PLAN_B_ID, "平均応答時間", ReleaseSuccessMetricStatus.NOT_ACHIEVED);

    MvcResult result = get("/api/v1/release-success-metrics");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(
            result,
            Set.of(
                idString(OLDEST_WITH_LARGEST_ID),
                idString(OLDER_WITH_THIRD_ID),
                idString(NEWER_WITH_SMALLEST_ID),
                idString(NEWER_WITH_SECOND_ID)));
    assertThat(elements)
        .extracting(element -> element.get("id"))
        .containsExactly(
            idString(NEWER_WITH_SECOND_ID),
            idString(NEWER_WITH_SMALLEST_ID),
            idString(OLDER_WITH_THIRD_ID),
            idString(OLDEST_WITH_LARGEST_ID));
    assertThat(elements)
        .extracting(element -> element.get("status"))
        .containsExactly(
            ReleaseSuccessMetricStatus.NOT_ACHIEVED.name(),
            ReleaseSuccessMetricStatus.ACHIEVED.name(),
            ReleaseSuccessMetricStatus.MEASURING.name(),
            ReleaseSuccessMetricStatus.DEFINED.name());
    assertThat(elements)
        .extracting(element -> element.get("releasePlanId"))
        .containsExactly(
            idString(PLAN_B_ID), idString(PLAN_B_ID), idString(PLAN_A_ID), idString(PLAN_A_ID));
  }

  @Test
  @DisplayName("一覧の要素は、release_success_metricsの全属性を持ち、IDと作成者は文字列・目標値は数値で返す（PO・開発者のいないプロダクトでも、操作者を指定せずに参照できる）")
  void shouldListMetricContent() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(defined(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "週次アクティブユーザー数", 1200L, NEWER_AT));

    MvcResult result = get("/api/v1/release-success-metrics");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID)));
    assertThat(elements).hasSize(1);
    Map<String, Object> element = elements.get(0);
    assertThat(element.get("releasePlanId")).isEqualTo(idString(PLAN_A_ID));
    assertThat(element.get("name")).isEqualTo("週次アクティブユーザー数");
    assertThat(((Number) element.get("targetValue")).longValue()).isEqualTo(1200L);
    assertThat(element.get("measurementMethod")).isEqualTo(MEASUREMENT_METHOD);
    assertThat(element.get("measurementFrequency")).isEqualTo(MEASUREMENT_FREQUENCY);
    assertThat(element.get("unit")).isEqualTo(UNIT);
    assertThat(element.get("status")).isEqualTo(ReleaseSuccessMetricStatus.DEFINED.name());
    assertThat(element.get("createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(element.get("createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(element.get("updatedAt")).isEqualTo("2026-12-13T10:30:00");
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだ成功指標を計画のIDと成功指標のIDで参照すると、操作者を指定しなくても200でその1件を返し、推移として状態・作成日時・更新日時を持つ")
  void shouldReturnSelectedMetric() throws Exception {
    // 同じ計画の別の成功指標も保存し、指定した ID の成功指標だけを返すことを確かめる
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    ReleaseSuccessMetric target = defined(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "解約率", 3L, NEWER_AT);
    target.update(5L, "請求システムの月次解約レポートの値を使う", "MONTHLY", UPDATED_AT);
    saveAll(defined(NEWER_WITH_SECOND_ID, PLAN_B_ID, "有料会員数", 500L, NEWER_AT), target);
    setStatusInDb(PLAN_B_ID, "解約率", ReleaseSuccessMetricStatus.MEASURING);

    MvcResult result = get(detailPath(PLAN_B_ID, NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo(idString(PLAN_B_ID));
    assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo("解約率");
    assertThat(JsonPath.<Number>read(json, "$.targetValue").longValue()).isEqualTo(5L);
    assertThat(JsonPath.<Object>read(json, "$.measurementMethod"))
        .isEqualTo("請求システムの月次解約レポートの値を使う");
    assertThat(JsonPath.<Object>read(json, "$.measurementFrequency")).isEqualTo("MONTHLY");
    assertThat(JsonPath.<Object>read(json, "$.unit")).isEqualTo(UNIT);
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(ReleaseSuccessMetricStatus.MEASURING.name());
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-13T15:00:00");
  }

  @Test
  @DisplayName("参照（一覧・詳細）の前後で、成功指標の行の状態・version・更新日時は変わらず、成功指標のイベントも発行しない")
  void shouldNotChangeMetricWhenViewed() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(defined(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "週次アクティブユーザー数", 1200L, NEWER_AT));
    Map<String, Object> before = rowOf(PLAN_A_ID, "週次アクティブユーザー数");

    MvcResult listResult = get("/api/v1/release-success-metrics");
    MvcResult detailResult = get(detailPath(PLAN_A_ID, NEWER_WITH_SMALLEST_ID));
    entityManager.flush();

    assertThat(listResult.getResponse().getStatus()).isEqualTo(200);
    assertThat(detailResult.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> after = rowOf(PLAN_A_ID, "週次アクティブユーザー数");
    assertThat(after.get("status"))
        .isEqualTo(ReleaseSuccessMetricStatus.DEFINED.name())
        .isEqualTo(before.get("status"));
    assertThat(after.get("version")).isEqualTo(before.get("version"));
    assertThat(after.get("updated_at")).isEqualTo(before.get("updated_at"));
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別の計画に属する実在する成功指標を指定すると、成功指標が見つからない404のProblem Detailsを返す（UC-AD-012 前置条件2）")
  void shouldReturnNotFoundForMetricOfAnotherPlan() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveAll(defined(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "解約率", 3L, NEWER_AT));

    MvcResult result = get(detailPath(PLAN_A_ID, NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 404);
    assertThat(detailOf(result))
        .isEqualTo(
            NotFoundExceptions.successMetricOf(PLAN_A_ID, NEWER_WITH_SMALLEST_ID).getMessage());
  }

  @Test
  @DisplayName("存在する計画に存在しない成功指標のIDを指定すると、成功指標が見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingMetric() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    SnowflakeId missingMetricId = SnowflakeId.of(7_785_999L);

    MvcResult result = get(detailPath(PLAN_A_ID, missingMetricId));

    assertProblem(result, 404);
    assertThat(detailOf(result))
        .isEqualTo(NotFoundExceptions.successMetricOf(PLAN_A_ID, missingMetricId).getMessage());
  }

  @Test
  @DisplayName("存在しないリリース計画のIDを指定すると、計画が見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingPlanId = SnowflakeId.of(7_785_998L);

    MvcResult result = get(detailPath(missingPlanId, NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 404);
    // 経路がない場合も 404 の Problem Details になるため、計画が見つからない例外から作った応答であることを detail で区別する
    assertThat(detailOf(result))
        .isEqualTo(NotFoundExceptions.releasePlan(missingPlanId).getMessage());
  }

  @Test
  @DisplayName("数値でないリリース計画のIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericPlanId() throws Exception {
    MvcResult result =
        get("/api/v1/release-plans/abc/success-metrics/" + idString(NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 400);
  }

  @Test
  @DisplayName("数値でない成功指標のIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericMetricId() throws Exception {
    MvcResult result = get("/api/v1/release-plans/" + idString(PLAN_A_ID) + "/success-metrics/abc");

    assertProblem(result, 400);
  }
}
