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
import org.jspecify.annotations.Nullable;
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
import undecided.agiloom.releaseManagement.spi.FeedbackStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバックの参照（UC-AD-016）の統合テスト。
 *
 * <p>releases に保存した計画と release_feedbacks に保存したフィードバックを、参照 API（一覧・詳細）から実 DB を通して確かめる。
 * 参照は UC-AD-016 の関連アクター（ACT-01・ACT-02・ACT-05）の全員に許すため、計画は productDiscovery に存在しないプロダクト ID
 * （PO も開発者もいない）で作り、操作者を指定せずに参照できることを確かめる。参照は状態を変えず、イベントも発行しない（UC-AD-016
 * 関連イベント「-」）ため、参照の前後で行の状態・version・更新日時が変わらないことと、EVT-AD-010 が発行されないことも確かめる。
 * アプリケーションのコンテキストが起動することで、requirementBacklog のフィードバックの参照 API と Bean 名・パスが衝突しないことも
 * 確かめる。
 *
 * <p>新規以外の状態にする操作はこの UC の範囲外のため、DB の行を直接書き換えて作る。一覧は全件を返すため、ほかのテストが残した行の
 * 影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ViewReleaseFeedbackMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("フィードバックの参照の統合テスト（UC-AD-016）")
class ViewReleaseFeedbackMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ViewFeedbackCollectedRecorder viewFeedbackCollectedRecorder() {
      return new ViewFeedbackCollectedRecorder();
    }
  }

  static class ViewFeedbackCollectedRecorder {
    @EventListener
    void on(FeedbackCollected event) {
      RECORDED_EVENTS.add(event);
    }
  }

  // productDiscovery に存在しないプロダクト ID。参照がプロダクトでの役割を判定しないことを確かめるために使う
  private static final SnowflakeId PRODUCT_WITHOUT_TEAM_ID = SnowflakeId.of(7_789_001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7_789_101L);

  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(7_789_201L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(7_789_202L);

  private static final LocalDateTime OLDEST_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する。
  // 状態は 4 値すべてを混ぜ、状態で絞り込む誤りを区別する。計画も 2 つに分け、特定の計画に限る誤りを区別する
  private static final SnowflakeId OLDEST_WITH_LARGEST_ID = SnowflakeId.of(7_789_340L);
  private static final SnowflakeId OLDER_WITH_THIRD_ID = SnowflakeId.of(7_789_330L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_789_310L);
  private static final SnowflakeId NEWER_WITH_SECOND_ID = SnowflakeId.of(7_789_320L);

  private static final String USER_NAME = "山田 花子";
  private static final String CATEGORY = "FEATURE_REQUEST";
  private static final String IMPORTANCE = "HIGH";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ReleasePlanRepository releasePlanRepository;
  @Autowired private ReleaseFeedbackRepository releaseFeedbackRepository;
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

  /** 新規のフィードバックを作る。分類・重要度を null にすれば未入力になる。 */
  private static Feedback feedback(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String content,
      @Nullable String category,
      @Nullable String importance,
      LocalDateTime createdAt) {
    return Feedback.collect(
        id, releasePlanId, USER_NAME, content, category, importance, createdAt);
  }

  /** フィードバックを保存し、参照が DB から読み直すよう永続化コンテキストを空にする。 */
  private void saveAll(Feedback... feedbacks) {
    for (Feedback feedback : feedbacks) {
      releaseFeedbackRepository.saveAndFlush(feedback);
    }
    entityManager.clear();
  }

  /**
   * 計画と内容で特定したフィードバックの行の状態を書き換える。新規以外へ遷移させる操作はこの UC の範囲外のため DB の行を直接書き換え、
   * 参照が DB から読み直すよう永続化コンテキストを空にする。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、
   * ID ではなく計画と内容で行を特定する。
   */
  private void changeStatusInDb(
      SnowflakeId releasePlanId, String content, FeedbackStatus status) {
    jdbcTemplate.update(
        "UPDATE undecided_ag.release_feedbacks SET status = ?"
            + " WHERE release_plan_id = ? AND content = ?",
        status.name(),
        releasePlanId.value(),
        content);
    entityManager.clear();
  }

  /** 計画と内容で特定したフィードバックの行の、状態・version・更新日時を返す。 */
  private Map<String, Object> rowOf(SnowflakeId releasePlanId, String content) {
    return jdbcTemplate.queryForMap(
        "SELECT status, version, updated_at FROM undecided_ag.release_feedbacks"
            + " WHERE release_plan_id = ? AND content = ?",
        releasePlanId.value(),
        content);
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
  }

  private static String detailPath(SnowflakeId releasePlanId, SnowflakeId feedbackId) {
    return "/api/v1/release-plans/" + idString(releasePlanId) + "/feedbacks/" + idString(feedbackId);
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
  @DisplayName("一覧は200で、全計画の4状態のフィードバックを絞り込まずに、作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListAllStatusesNewestFirstThenByIdDescending() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveAll(
        feedback(OLDEST_WITH_LARGEST_ID, PLAN_A_ID, "通知が多すぎる", null, null, OLDEST_AT),
        feedback(OLDER_WITH_THIRD_ID, PLAN_A_ID, "画面の表示が遅い", null, null, OLDER_AT),
        feedback(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "検索結果を保存したい", null, null, NEWER_AT),
        feedback(NEWER_WITH_SECOND_ID, PLAN_B_ID, "ダークモードがほしい", null, null, NEWER_AT));
    changeStatusInDb(PLAN_A_ID, "画面の表示が遅い", FeedbackStatus.IN_PROGRESS);
    changeStatusInDb(PLAN_B_ID, "検索結果を保存したい", FeedbackStatus.COMPLETED);
    changeStatusInDb(PLAN_B_ID, "ダークモードがほしい", FeedbackStatus.ON_HOLD);

    MvcResult result = get("/api/v1/release-feedbacks");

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
            FeedbackStatus.ON_HOLD.name(),
            FeedbackStatus.COMPLETED.name(),
            FeedbackStatus.IN_PROGRESS.name(),
            FeedbackStatus.NEW.name());
    assertThat(elements)
        .extracting(element -> element.get("releasePlanId"))
        .containsExactly(
            idString(PLAN_B_ID), idString(PLAN_B_ID), idString(PLAN_A_ID), idString(PLAN_A_ID));
  }

  @Test
  @DisplayName("一覧の要素は、release_feedbacksの全属性を持ち、IDは文字列、未入力の分類・重要度は null で返す（PO・開発者のいないプロダクトでも、操作者を指定せずに参照できる）")
  void shouldListFeedbackContent() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(
        feedback(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "検索結果を保存したい", CATEGORY, IMPORTANCE, NEWER_AT),
        feedback(OLDER_WITH_THIRD_ID, PLAN_A_ID, "通知が多すぎる", null, null, OLDER_AT));

    MvcResult result = get("/api/v1/release-feedbacks");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID), idString(OLDER_WITH_THIRD_ID)));
    assertThat(elements).hasSize(2);
    Map<String, Object> withCodes = elements.get(0);
    assertThat(withCodes.get("id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(withCodes.get("releasePlanId")).isEqualTo(idString(PLAN_A_ID));
    assertThat(withCodes.get("userName")).isEqualTo(USER_NAME);
    assertThat(withCodes.get("content")).isEqualTo("検索結果を保存したい");
    assertThat(withCodes.get("category")).isEqualTo(CATEGORY);
    assertThat(withCodes.get("importance")).isEqualTo(IMPORTANCE);
    assertThat(withCodes.get("status")).isEqualTo(FeedbackStatus.NEW.name());
    assertThat(withCodes.get("createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(withCodes.get("updatedAt")).isEqualTo("2026-12-13T10:30:00");
    Map<String, Object> withoutCodes = elements.get(1);
    assertThat(withoutCodes.get("id")).isEqualTo(idString(OLDER_WITH_THIRD_ID));
    assertThat(withoutCodes.get("category")).isNull();
    assertThat(withoutCodes.get("importance")).isNull();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだフィードバックを計画のIDとフィードバックのIDで参照すると、操作者を指定しなくても200でその1件の全属性を返す")
  void shouldReturnSelectedFeedback() throws Exception {
    // 同じ計画の別のフィードバックも保存し、指定した ID のフィードバックだけを返すことを確かめる
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveAll(
        feedback(NEWER_WITH_SECOND_ID, PLAN_B_ID, "ダークモードがほしい", null, null, NEWER_AT),
        feedback(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "検索結果を保存したい", CATEGORY, IMPORTANCE, OLDER_AT));

    MvcResult result = get(detailPath(PLAN_B_ID, NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo(idString(PLAN_B_ID));
    assertThat(JsonPath.<Object>read(json, "$.userName")).isEqualTo(USER_NAME);
    assertThat(JsonPath.<Object>read(json, "$.content")).isEqualTo("検索結果を保存したい");
    assertThat(JsonPath.<Object>read(json, "$.category")).isEqualTo(CATEGORY);
    assertThat(JsonPath.<Object>read(json, "$.importance")).isEqualTo(IMPORTANCE);
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo(FeedbackStatus.NEW.name());
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-05T09:00:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-05T09:00:00");
  }

  @Test
  @DisplayName("新規以外の状態（対応中）のフィードバックを参照すると、200で状態をそのコード値で返す")
  void shouldReturnSelectedFeedbackInProgress() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(feedback(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "通知が多すぎる", null, null, NEWER_AT));
    changeStatusInDb(PLAN_A_ID, "通知が多すぎる", FeedbackStatus.IN_PROGRESS);

    MvcResult result = get(detailPath(PLAN_A_ID, NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.category")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.importance")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(FeedbackStatus.IN_PROGRESS.name());
  }

  @Test
  @DisplayName("参照（一覧・詳細）の前後で、フィードバックの行の状態・version・更新日時は変わらず、フィードバックのイベント（EVT-AD-010）も発行しない")
  void shouldNotChangeFeedbackWhenViewed() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveAll(feedback(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "通知が多すぎる", null, null, NEWER_AT));
    Map<String, Object> before = rowOf(PLAN_A_ID, "通知が多すぎる");

    MvcResult listResult = get("/api/v1/release-feedbacks");
    MvcResult detailResult = get(detailPath(PLAN_A_ID, NEWER_WITH_SMALLEST_ID));
    entityManager.flush();

    assertThat(listResult.getResponse().getStatus()).isEqualTo(200);
    assertThat(detailResult.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> after = rowOf(PLAN_A_ID, "通知が多すぎる");
    assertThat(after.get("status"))
        .isEqualTo(FeedbackStatus.NEW.name())
        .isEqualTo(before.get("status"));
    assertThat(after.get("version")).isEqualTo(before.get("version"));
    assertThat(after.get("updated_at")).isEqualTo(before.get("updated_at"));
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("別の計画に属する実在するフィードバックを指定すると、フィードバックが見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForFeedbackOfAnotherPlan() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveAll(feedback(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "検索結果を保存したい", null, null, NEWER_AT));

    MvcResult result = get(detailPath(PLAN_A_ID, NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 404);
    assertThat(detailOf(result))
        .isEqualTo(NotFoundExceptions.feedbackOf(PLAN_A_ID, NEWER_WITH_SMALLEST_ID).getMessage());
  }

  @Test
  @DisplayName("存在する計画に存在しないフィードバックのIDを指定すると、フィードバックが見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingFeedback() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    SnowflakeId missingFeedbackId = SnowflakeId.of(7_789_999L);

    MvcResult result = get(detailPath(PLAN_A_ID, missingFeedbackId));

    assertProblem(result, 404);
    assertThat(detailOf(result))
        .isEqualTo(NotFoundExceptions.feedbackOf(PLAN_A_ID, missingFeedbackId).getMessage());
  }

  @Test
  @DisplayName("存在しないリリース計画のIDを指定すると、計画が見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    SnowflakeId missingPlanId = SnowflakeId.of(7_789_998L);

    MvcResult result = get(detailPath(missingPlanId, NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 404);
    // 経路がない場合も 404 の Problem Details になるため、計画が見つからない例外から作った応答であることを detail で区別する
    assertThat(detailOf(result)).isEqualTo(NotFoundExceptions.releasePlan(missingPlanId).getMessage());
  }

  @Test
  @DisplayName("数値でないリリース計画のIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericPlanId() throws Exception {
    MvcResult result =
        get("/api/v1/release-plans/abc/feedbacks/" + idString(NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 400);
  }

  @Test
  @DisplayName("数値でないフィードバックのIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericFeedbackId() throws Exception {
    MvcResult result = get("/api/v1/release-plans/" + idString(PLAN_A_ID) + "/feedbacks/abc");

    assertProblem(result, 400);
  }
}
