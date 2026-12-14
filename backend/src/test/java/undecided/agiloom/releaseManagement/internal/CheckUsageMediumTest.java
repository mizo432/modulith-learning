package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.agiloom.releaseManagement.spi.UsageChecked;

/**
 * 利用状況の確認（UC-AD-009）の統合テスト。
 *
 * <p>コマンド API（POST）から usages の行の登録、EVT-AD-006（{@link UsageChecked}）の受信までを実 DB で通して確かめる。ES-07 は
 * 外部システムのため、{@code @Primary} のスタブで置き換え、問い合わせの内容を記録して、返す結果をテストごとに決める。拒否した場合は
 * 行もイベントもなく、ES-07 にも問い合わせないことを確かめる。ES-07 に接続できない場合は
 * {@link CheckUsageAnalyticsFailureMediumTest} で確かめる。
 *
 * <p>UC-AD-009 の関連アクターは ACT-02（PO）・ACT-05（トラッキング担当）で、ACT-05 を判定する定義がないため、プロダクトでの役割を
 * 判定しない（計画 W3）。プロダクトもチームも用意せず、操作者も指定せずに確認できることを確かめる。テストのスキーマは Hibernate が
 * 生成し、ID の列は BIGINT にならないため、行は機能名で特定する。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, CheckUsageMediumTest.StubConfiguration.class})
@Transactional
@DisplayName("利用状況の確認の統合テスト（UC-AD-009）")
class CheckUsageMediumTest {

  static final List<UsageChecked> RECORDED_EVENTS = new CopyOnWriteArrayList<>();
  static final List<AnalyticsCall> ANALYTICS_CALLS = new CopyOnWriteArrayList<>();
  static volatile UsageAnalyticsResult analyticsResult = defaultResult();

  /** ES-07 に問い合わせた内容。 */
  record AnalyticsCall(String featureName, LocalDate periodStart, LocalDate periodEnd) {}

  private static UsageAnalyticsResult defaultResult() {
    return new UsageAnalyticsResult(1234, 56, "増加", 12.5);
  }

  @TestConfiguration
  static class StubConfiguration {
    @Bean
    UsageCheckedRecorder usageCheckedRecorder() {
      return new UsageCheckedRecorder();
    }

    /** ES-07 のスタブ。問い合わせの内容を記録し、{@link #analyticsResult} を返す。 */
    @Bean
    @Primary
    UsageAnalyticsClient stubUsageAnalyticsClient() {
      return new UsageAnalyticsClient(RestClient.create(), null) {
        @Override
        UsageAnalyticsResult fetchUsage(
            String featureName, LocalDate periodStart, LocalDate periodEnd) {
          ANALYTICS_CALLS.add(new AnalyticsCall(featureName, periodStart, periodEnd));
          return analyticsResult;
        }
      };
    }
  }

  static class UsageCheckedRecorder {
    @EventListener
    void on(UsageChecked event) {
      RECORDED_EVENTS.add(event);
    }
  }

  // ほかのテストの行と混ざらないよう、このテストだけの機能名にする
  private static final String FEATURE_NAME = "UC-AD-009 統合テスト用機能";
  private static final LocalDate PERIOD_START = LocalDate.of(2026, 11, 1);
  private static final LocalDate PERIOD_END = LocalDate.of(2026, 11, 30);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    ANALYTICS_CALLS.clear();
    analyticsResult = defaultResult();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  private static String body(
      @Nullable String featureName, @Nullable String periodStart, @Nullable String periodEnd) {
    StringBuilder json = new StringBuilder("{");
    for (String[] field :
        new String[][] {
          {"featureName", featureName}, {"periodStart", periodStart}, {"periodEnd", periodEnd}
        }) {
      if (field[1] == null) {
        continue;
      }
      if (json.length() > 1) {
        json.append(",");
      }
      json.append("\"%s\":\"%s\"".formatted(field[0], field[1]));
    }
    return json.append("}").toString();
  }

  private static String validBody() {
    return body(FEATURE_NAME, "2026-11-01", "2026-11-30");
  }

  private MvcResult post(String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post("/api/v1/usages")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private List<Map<String, Object>> rowsInDb(String featureName) {
    return jdbcTemplate.queryForList(
        "SELECT feature_name, period_start, period_end, usage_count, active_user_count,"
            + " access_trend, average_usage_minutes, status, version, created_at, updated_at"
            + " FROM undecided_ag.usages WHERE feature_name = ? ORDER BY period_start",
        featureName);
  }

  private Map<String, Object> singleRowInDb() {
    List<Map<String, Object>> rows = rowsInDb(FEATURE_NAME);
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static LocalDate date(Map<String, Object> row, String column) {
    return ((Date) Objects.requireNonNull(row.get(column))).toLocalDate();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  /** 拒否した場合: 行もイベントもなく、ES-07 にも問い合わせていない。 */
  private void assertNothingHappened(String featureName) {
    assertThat(rowsInDb(featureName)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
    assertThat(ANALYTICS_CALLS).isEmpty();
  }

  // ---- 正常系（基本フロー2〜5、後置条件） ----

  @Test
  @DisplayName("プロダクトもチームもなく操作者も指定せずに確認したとき、201で登録した利用状況を返し、取得した値を持つ完了の行が1件登録される")
  void shouldRegisterCompletedUsage() throws Exception {
    MvcResult result = post(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isInstanceOf(String.class);
    assertThat(JsonPath.<Object>read(json, "$.featureName")).isEqualTo(FEATURE_NAME);
    assertThat(JsonPath.<Object>read(json, "$.periodStart")).isEqualTo("2026-11-01");
    assertThat(JsonPath.<Object>read(json, "$.periodEnd")).isEqualTo("2026-11-30");
    assertThat(JsonPath.<Object>read(json, "$.usageCount")).isEqualTo(1234);
    assertThat(JsonPath.<Object>read(json, "$.activeUserCount")).isEqualTo(56);
    assertThat(JsonPath.<Object>read(json, "$.accessTrend")).isEqualTo("増加");
    assertThat(JsonPath.<Object>read(json, "$.averageUsageMinutes")).isEqualTo(12.5);
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("COMPLETED");

    Map<String, Object> row = singleRowInDb();
    assertThat(date(row, "period_start")).isEqualTo(PERIOD_START);
    assertThat(date(row, "period_end")).isEqualTo(PERIOD_END);
    assertThat(number(row, "usage_count")).isEqualTo(1234L);
    assertThat(number(row, "active_user_count")).isEqualTo(56L);
    assertThat(row.get("access_trend")).isEqualTo("増加");
    assertThat(((Number) Objects.requireNonNull(row.get("average_usage_minutes"))).doubleValue())
        .isEqualTo(12.5);
    assertThat(row.get("status")).isEqualTo("COMPLETED");
    assertThat(number(row, "version")).isZero();
    assertThat(row.get("created_at")).isNotNull();
    assertThat(row.get("updated_at")).isNotNull();
  }

  @Test
  @DisplayName("ES-07には、本文の機能名・測定期間開始・測定期間終了で1回だけ問い合わせる（基本フロー3）")
  void shouldFetchFromAnalyticsOnce() throws Exception {
    post(validBody());

    assertThat(ANALYTICS_CALLS)
        .containsExactly(new AnalyticsCall(FEATURE_NAME, PERIOD_START, PERIOD_END));
  }

  @Test
  @DisplayName("UsageChecked（EVT-AD-006）が1回発行され、応答のID・機能名・測定期間・利用頻度・アクティブユーザー数・アクセス傾向を持つ（後置条件）")
  void shouldPublishUsageCheckedOnce() throws Exception {
    MvcResult result = post(validBody());

    assertThat(RECORDED_EVENTS).hasSize(1);
    UsageChecked event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.usageId().value())).isEqualTo(responseId);
    assertThat(event.featureName()).isEqualTo(FEATURE_NAME);
    assertThat(event.periodStart()).isEqualTo(PERIOD_START);
    assertThat(event.periodEnd()).isEqualTo(PERIOD_END);
    assertThat(event.usageCount()).isEqualTo(1234);
    assertThat(event.activeUserCount()).isEqualTo(56);
    assertThat(event.accessTrend()).isEqualTo("増加");
  }

  @Test
  @DisplayName("ES-07が任意項目を返さなかったとき、NULLの任意項目を持つ完了の行が登録される（INF-AD-04 任意）")
  void shouldStoreNullOptionalValues() throws Exception {
    analyticsResult = new UsageAnalyticsResult(null, null, null, null);

    MvcResult result = post(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = singleRowInDb();
    assertThat(row.get("usage_count")).isNull();
    assertThat(row.get("active_user_count")).isNull();
    assertThat(row.get("access_trend")).isNull();
    assertThat(row.get("average_usage_minutes")).isNull();
    assertThat(row.get("status")).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName("機能名が最大文字数ちょうどのとき、そのまま保存される（ADR-002）")
  void shouldStoreMaxLengthFeatureName() throws Exception {
    String featureName = "あ".repeat(Usage.FEATURE_NAME_MAX_LENGTH);

    MvcResult result = post(body(featureName, "2026-11-01", "2026-11-30"));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowsInDb(featureName)).hasSize(1);
  }

  // ---- ES-07 の不正な応答値（代替フロー3a、ES-07 制約「取得されたデータは正確に記録する」） ----

  static Stream<Arguments> invalidAnalyticsResults() {
    return Stream.of(
        Arguments.of("負の利用頻度", new UsageAnalyticsResult(-1, 56, "増加", 12.5)),
        Arguments.of("負のアクティブユーザー数", new UsageAnalyticsResult(1234, -1, "増加", 12.5)),
        Arguments.of("負の平均利用時間", new UsageAnalyticsResult(1234, 56, "増加", -0.5)),
        Arguments.of(
            "最大文字数を超えるアクセス傾向",
            new UsageAnalyticsResult(
                1234, 56, "増".repeat(Usage.ACCESS_TREND_MAX_LENGTH + 1), 12.5)));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidAnalyticsResults")
  @DisplayName("ES-07が利用状況として不正な値を返したとき、502（problem+json）で再試行を促し、行もイベントもない")
  void shouldReturnBadGatewayForInvalidAnalyticsValues(
      String description, UsageAnalyticsResult invalid) throws Exception {
    analyticsResult = invalid;

    MvcResult result = post(validBody());

    assertProblem(result, 502);
    assertThat(JsonPath.<String>read(result.getResponse().getContentAsString(), "$.detail"))
        .contains("再試行");
    assertThat(rowsInDb(FEATURE_NAME)).isEmpty();
    assertThat(RECORDED_EVENTS).isEmpty();
    assertThat(ANALYTICS_CALLS).hasSize(1);
  }

  // ---- 単一性（INF-AD-04: 1つの機能の1測定期間に対する利用状況が1つ） ----

  @Test
  @DisplayName("同じ機能名・測定期間でもう一度確認したとき、409（problem+json）となり、ES-07に問い合わせず、行もイベントも増えない")
  void shouldRejectDuplicateFeatureAndPeriod() throws Exception {
    MvcResult first = post(validBody());
    MvcResult second = post(validBody());

    assertThat(first.getResponse().getStatus()).isEqualTo(201);
    assertProblem(second, 409);
    assertThat(JsonPath.<String>read(second.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo("Usage already exists for the same feature and measurement period");
    assertThat(rowsInDb(FEATURE_NAME)).hasSize(1);
    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(ANALYTICS_CALLS).hasSize(1);
  }

  @Test
  @DisplayName("同じ機能名でも測定期間が違えば、別の利用状況として登録される（同一性は機能名＋測定期間）")
  void shouldRegisterSameFeatureForDifferentPeriods() throws Exception {
    MvcResult november = post(validBody());
    MvcResult december = post(body(FEATURE_NAME, "2026-12-01", "2026-12-31"));

    assertThat(november.getResponse().getStatus()).isEqualTo(201);
    assertThat(december.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowsInDb(FEATURE_NAME))
        .extracting(row -> date(row, "period_start"))
        .containsExactly(PERIOD_START, LocalDate.of(2026, 12, 1));
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  // ---- 入力エラー ----

  @Test
  @DisplayName("機能名が空白だけのとき、400となり、ES-07に問い合わせず、行もイベントもない（INF-AD-04 機能名 必須）")
  void shouldRejectBlankFeatureName() throws Exception {
    MvcResult result = post(body("  ", "2026-11-01", "2026-11-30"));

    assertProblem(result, 400);
    assertNothingHappened("  ");
  }

  @Test
  @DisplayName("機能名が最大文字数を1文字超えるとき、400となり、ES-07に問い合わせず、行もイベントもない")
  void shouldRejectTooLongFeatureName() throws Exception {
    String featureName = "あ".repeat(Usage.FEATURE_NAME_MAX_LENGTH + 1);

    MvcResult result = post(body(featureName, "2026-11-01", "2026-11-30"));

    assertProblem(result, 400);
    assertNothingHappened(featureName);
  }

  @Test
  @DisplayName("測定期間終了を省略したとき、400となり、ES-07に問い合わせず、行もイベントもない（INF-AD-04 測定期間 必須）")
  void shouldRejectMissingPeriodEnd() throws Exception {
    MvcResult result = post(body(FEATURE_NAME, "2026-11-01", null));

    assertProblem(result, 400);
    assertNothingHappened(FEATURE_NAME);
  }

  @Test
  @DisplayName("測定期間の開始が終了より後のとき、400となり、ES-07に問い合わせず、行もイベントもない")
  void shouldRejectPeriodStartAfterEnd() throws Exception {
    MvcResult result = post(body(FEATURE_NAME, "2026-11-30", "2026-11-01"));

    assertProblem(result, 400);
    assertNothingHappened(FEATURE_NAME);
  }

  @Test
  @DisplayName("測定期間が日付として読めないとき、400となり、ES-07に問い合わせず、行もイベントもない")
  void shouldRejectUnreadableDate() throws Exception {
    MvcResult result = post(body(FEATURE_NAME, "2026-13-01", "2026-11-30"));

    assertProblem(result, 400);
    assertNothingHappened(FEATURE_NAME);
  }
}
