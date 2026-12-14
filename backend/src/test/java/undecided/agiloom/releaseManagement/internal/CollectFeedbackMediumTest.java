package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.agiloom.releaseManagement.spi.FeedbackCollected;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバックの収集（UC-AD-015）の統合テスト。
 *
 * <p>保存済みのリリース計画を用意し、コマンド API（POST）から release_feedbacks の行の登録と EVT-AD-010
 * （{@link FeedbackCollected}）の受信までを通して確かめる。計画のプロダクトにはチームを作らない。ACT-01 従業員はチームに属さなくても
 * 収集できるため、プロダクトでの役割を判定しないことをこの状態で確かめる（docs/plans/issue-788-plan.md F1）。アプリケーションの
 * コンテキストが起動することで、requirementBacklog の Feedback とエンティティ名・Bean 名が衝突しないことも確かめる（F6）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, CollectFeedbackMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("フィードバックの収集の統合テスト（UC-AD-015）")
class CollectFeedbackMediumTest {

  static final List<FeedbackCollected> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    FeedbackCollectedRecorder feedbackCollectedRecorder() {
      return new FeedbackCollectedRecorder();
    }
  }

  static class FeedbackCollectedRecorder {
    @EventListener
    void on(FeedbackCollected event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId PLAN_CREATED_BY = SnowflakeId.of(1_150_101L);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);

  private static final String USER_NAME = "山田 花子";
  private static final String CONTENT = "検索結果の並び順を保存できるようにしてほしい";
  private static final String CATEGORY = "FEATURE_REQUEST";
  private static final String IMPORTANCE = "HIGH";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_510_000L;

  private SnowflakeId releasePlanId;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    // チームを持たないプロダクトの計画にする（役割の判定がないことを確かめるため、F1）
    releasePlanId = createReleasePlan(SnowflakeId.of(nextId++));
  }

  /** 計画中のリリース計画を保存し、DB に反映する。 */
  private SnowflakeId createReleasePlan(SnowflakeId productId) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    entityManager.persist(
        ReleasePlan.plan(
            id,
            productId,
            RELEASE_NAME,
            "1.2.0",
            PLANNED_DATE,
            null,
            PLAN_CREATED_BY,
            PLAN_CREATED_AT));
    entityManager.flush();
    return id;
  }

  private static String body(String userName, String content) {
    return "{\"userName\":\"%s\",\"content\":\"%s\"}".formatted(userName, content);
  }

  private static String fullBody(String category, String importance) {
    return "{\"userName\":\"%s\",\"content\":\"%s\",\"category\":\"%s\",\"importance\":\"%s\"}"
        .formatted(USER_NAME, CONTENT, category, importance);
  }

  private MvcResult post(String targetReleasePlanId, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                MockMvcRequestBuilders.post(
                        "/api/v1/release-plans/" + targetReleasePlanId + "/feedbacks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    // JdbcTemplate は Hibernate の未反映の INSERT を見ないため、DB の値を確かめる前に反映する
    entityManager.flush();
    return result;
  }

  private MvcResult post(SnowflakeId targetReleasePlanId, String body) throws Exception {
    return post(String.valueOf(targetReleasePlanId.value()), body);
  }

  private MvcResult post(String body) throws Exception {
    return post(releasePlanId, body);
  }

  /**
   * 対象の計画のフィードバックの行を返す。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、ID ではなく
   * リリース計画 ID で行を特定する。
   */
  private Map<String, Object> rowInDb() {
    return jdbcTemplate.queryForMap(
        "SELECT release_plan_id, user_name, content, category, importance, status, version,"
            + " created_at, updated_at"
            + " FROM undecided_ag.release_feedbacks WHERE release_plan_id = ?",
        releasePlanId.value());
  }

  private long countInDb(SnowflakeId targetReleasePlanId) {
    return Objects.requireNonNull(
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM undecided_ag.release_feedbacks WHERE release_plan_id = ?",
            Long.class,
            targetReleasePlanId.value()));
  }

  private long countInDb() {
    return countInDb(releasePlanId);
  }

  private static long number(Map<String, Object> row, String column) {
    return ((Number) Objects.requireNonNull(row.get(column))).longValue();
  }

  private static LocalDateTime dateTime(Map<String, Object> row, String column) {
    return ((Timestamp) Objects.requireNonNull(row.get(column))).toLocalDateTime();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private void assertNothingStored(MvcResult result, int status) {
    assertProblem(result, status);
    assertThat(countInDb()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 正常系（基本フロー3〜6、後置条件） ----

  @Test
  @DisplayName("チームに属さない利用者が収集したとき、201で新規のフィードバックを返し、release_feedbacksに入力内容・新規・version 0の行が1件登録される（F1・F4）")
  void shouldCollectRowWithoutRoleCheck() throws Exception {
    MvcResult result = post(fullBody(CATEGORY, IMPORTANCE));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId"))
        .isEqualTo(String.valueOf(releasePlanId.value()));
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("NEW");

    assertThat(countInDb()).isEqualTo(1);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("user_name")).isEqualTo(USER_NAME);
    assertThat(row.get("content")).isEqualTo(CONTENT);
    assertThat(row.get("category")).isEqualTo(CATEGORY);
    assertThat(row.get("importance")).isEqualTo(IMPORTANCE);
    assertThat(row.get("status")).isEqualTo("NEW");
    assertThat(number(row, "version")).isZero();
    assertThat(dateTime(row, "updated_at")).isEqualTo(dateTime(row, "created_at"));
  }

  @Test
  @DisplayName("分類・重要度を省略したとき、201で収集でき、行の分類・重要度はNULLになる（任意）")
  void shouldCollectWithoutOptionalFields() throws Exception {
    MvcResult result = post(body(USER_NAME, CONTENT));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("category")).isNull();
    assertThat(row.get("importance")).isNull();
  }

  @Test
  @DisplayName("分類・重要度が空白だけのとき、未入力として201で収集し、行の分類・重要度はNULLになる（F5）")
  void shouldTreatBlankOptionalFieldsAsMissing() throws Exception {
    MvcResult result = post(fullBody("   ", " "));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> row = rowInDb();
    assertThat(row.get("category")).isNull();
    assertThat(row.get("importance")).isNull();
  }

  @Test
  @DisplayName("収集したとき、FeedbackCollected（EVT-AD-010）が1回発行され、応答のフィードバックID・計画ID・入力内容・保存した作成日時を持つ（後置条件）")
  void shouldPublishCollectedOnce() throws Exception {
    MvcResult result = post(fullBody(CATEGORY, IMPORTANCE));

    assertThat(RECORDED_EVENTS).hasSize(1);
    FeedbackCollected event = RECORDED_EVENTS.get(0);
    String responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    assertThat(String.valueOf(event.feedbackId().value())).isEqualTo(responseId);
    assertThat(event.releasePlanId()).isEqualTo(releasePlanId);
    assertThat(event.userName()).isEqualTo(USER_NAME);
    assertThat(event.content()).isEqualTo(CONTENT);
    assertThat(event.category()).isEqualTo(CATEGORY);
    assertThat(event.importance()).isEqualTo(IMPORTANCE);
    // DB の timestamp はマイクロ秒精度のため、保存した作成日時と同じ時刻であることを 1 ミリ秒以内で確かめる
    assertThat(event.createdAt())
        .isCloseTo(dateTime(rowInDb(), "created_at"), within(1, ChronoUnit.MILLIS));
  }

  @Test
  @DisplayName("内容が2000文字ちょうどのとき、201で収集でき、行に全文が保存される（UC 制約2の境界）")
  void shouldAcceptMaxLengthContent() throws Exception {
    String content = "あ".repeat(Feedback.CONTENT_MAX_LENGTH);

    MvcResult result = post(body(USER_NAME, content));

    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(rowInDb().get("content")).isEqualTo(content);
  }

  @Test
  @DisplayName("同じ計画に同じ利用者名・内容で2回収集したとき、どちらも201で2件登録される（一意制約を持たない、F8）")
  void shouldAllowSameContentTwice() throws Exception {
    post(body(USER_NAME, CONTENT));

    MvcResult second = post(body(USER_NAME, CONTENT));

    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    assertThat(countInDb()).isEqualTo(2);
    assertThat(RECORDED_EVENTS).hasSize(2);
  }

  // ---- 入力エラー（代替フロー3a・制約1・制約2） ----

  @Test
  @DisplayName("内容が空白だけのとき、400となり行は登録されずイベントも発行されない（制約1）")
  void shouldRejectBlankContent() throws Exception {
    assertNothingStored(post(body(USER_NAME, "   ")), 400);
  }

  @Test
  @DisplayName("内容が2000文字を1文字超えるとき、400となり行は登録されずイベントも発行されない（制約2）")
  void shouldRejectTooLongContent() throws Exception {
    String content = "あ".repeat(Feedback.CONTENT_MAX_LENGTH + 1);

    assertNothingStored(post(body(USER_NAME, content)), 400);
  }

  @Test
  @DisplayName("利用者名が空白だけのとき、400となり行は登録されずイベントも発行されない（INF-AD-07 必須、F2）")
  void shouldRejectBlankUserName() throws Exception {
    assertNothingStored(post(body("   ", CONTENT)), 400);
  }

  @Test
  @DisplayName("分類がコード値の形式でないとき、400となり行は登録されずイベントも発行されない（ADR-004、F5）")
  void shouldRejectInvalidCategory() throws Exception {
    assertNothingStored(post(fullBody("feature_request", IMPORTANCE)), 400);
  }

  @Test
  @DisplayName("計画IDが数値でないとき、400となる")
  void shouldRejectNonNumericPlanId() throws Exception {
    MvcResult result = post("abc", body(USER_NAME, CONTENT));

    assertProblem(result, 400);
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ---- 対象のリリース計画が存在すること ----

  @Test
  @DisplayName("存在しない計画IDに収集したとき、404となり行は登録されずイベントも発行されない")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingId = SnowflakeId.of(nextId++);

    MvcResult result = post(missingId, body(USER_NAME, CONTENT));

    assertProblem(result, 404);
    assertThat(countInDb(missingId)).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
