package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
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
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveRecorded;
import undecided.agiloom.releaseManagement.spi.RetrospectiveStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブの参照（UC-AD-018）の統合テスト。
 *
 * <p>retrospectives に保存したレトロスペクティブを、参照 API（一覧・詳細）から実 DB を通して確かめる。参照は UC-AD-018 の関連
 * アクター（ACT-01〜ACT-05）の全員に許し、前置条件はレトロスペクティブの存在だけのため、スプリントは sprintExecution に存在しない
 * ID（PO・SM・開発者もいない）で作り、操作者を指定せずに参照できることを確かめる。参照は状態を変えず、イベントも発行しない
 * （UC-AD-018 関連イベント「-」）ため、参照の前後で行の状態・version・更新日時が変わらないことと、EVT-AD-011 が発行されないことも
 * 確かめる。アプリケーションのコンテキストが起動することで、ほかのモジュールの API と Bean 名・パスが衝突しないことも確かめる。
 *
 * <p>完了の状態にする操作はこの UC の範囲外のため、DB の行を直接書き換えて作る。一覧は全件を返すため、ほかのテストが残した行の
 * 影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ViewRetrospectiveMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("レトロスペクティブの参照の統合テスト（UC-AD-018）")
class ViewRetrospectiveMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ViewRetrospectiveRecordedRecorder viewRetrospectiveRecordedRecorder() {
      return new ViewRetrospectiveRecordedRecorder();
    }
  }

  static class ViewRetrospectiveRecordedRecorder {
    @EventListener
    void on(RetrospectiveRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7_791_101L);

  // sprintExecution に存在しないスプリントの ID。参照がスプリントの存在やプロダクトでの役割を判定しないことを確かめるために使う。
  // レトロスペクティブはスプリントごとに 1 つのため、レトロスペクティブごとに別のスプリントにする
  private static final SnowflakeId SPRINT_1_ID = SnowflakeId.of(7_791_201L);
  private static final SnowflakeId SPRINT_2_ID = SnowflakeId.of(7_791_202L);
  private static final SnowflakeId SPRINT_3_ID = SnowflakeId.of(7_791_203L);
  private static final SnowflakeId SPRINT_4_ID = SnowflakeId.of(7_791_204L);

  private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 12, 14, 15, 0);
  private static final LocalDateTime OLDEST_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する。
  // 状態は記録済・完了の両方を混ぜ、状態で絞り込む誤りを区別する。スプリントも別々にし、特定のスプリントに限る誤りを区別する
  private static final SnowflakeId OLDEST_WITH_LARGEST_ID = SnowflakeId.of(7_791_340L);
  private static final SnowflakeId OLDER_WITH_THIRD_ID = SnowflakeId.of(7_791_330L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_791_310L);
  private static final SnowflakeId NEWER_WITH_SECOND_ID = SnowflakeId.of(7_791_320L);

  private static final String KEEP = "デイリースクラムを15分以内に終えられた";
  private static final String PROBLEM = "レビュー待ちのプルリクエストが滞留した";
  private static final String TRY = "レビュー担当を毎朝決める";
  private static final int PARTICIPANT_COUNT = 6;

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private RetrospectiveRepository retrospectiveRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
  }

  /** 記録済のレトロスペクティブを作る。Problem・Try・参加者数を null にすれば未入力になる。 */
  private static Retrospective retrospective(
      SnowflakeId id,
      SnowflakeId sprintId,
      String keep,
      @Nullable String problem,
      @Nullable String tryItem,
      @Nullable Integer participantCount,
      LocalDateTime createdAt) {
    return Retrospective.record(
        id, sprintId, HELD_AT, keep, problem, tryItem, participantCount, CREATED_BY, createdAt);
  }

  /** レトロスペクティブを保存し、参照が DB から読み直すよう永続化コンテキストを空にする。 */
  private void saveAll(Retrospective... retrospectives) {
    for (Retrospective retrospective : retrospectives) {
      retrospectiveRepository.saveAndFlush(retrospective);
    }
    entityManager.clear();
  }

  /**
   * スプリントで特定したレトロスペクティブの行を完了にする。完了へ遷移させる操作はこの UC の範囲外のため DB の行を直接書き換え、
   * 参照が DB から読み直すよう永続化コンテキストを空にする。テストのスキーマは Hibernate が生成し、ID の列は BIGINT にならないため、
   * ID ではなくスプリント ID で行を特定する（RecordRetrospectiveMediumTest と同じ方法）。
   */
  private void completeInDb(SnowflakeId sprintId) {
    jdbcTemplate.update(
        "UPDATE undecided_ag.retrospectives SET status = ? WHERE sprint_id = ?",
        RetrospectiveStatus.COMPLETED.name(),
        sprintId.value());
    entityManager.clear();
  }

  /** スプリントで特定したレトロスペクティブの行の、状態・version・更新日時を返す。 */
  private Map<String, Object> rowOf(SnowflakeId sprintId) {
    return jdbcTemplate.queryForMap(
        "SELECT status, version, updated_at FROM undecided_ag.retrospectives WHERE sprint_id = ?",
        sprintId.value());
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
  }

  private static String detailPath(SnowflakeId sprintId) {
    return "/api/v1/sprints/" + idString(sprintId) + "/retrospective";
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
  @DisplayName("一覧は200で、全スプリントの記録済・完了のレトロスペクティブを絞り込まずに、作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListAllStatusesNewestFirstThenByIdDescending() throws Exception {
    saveAll(
        retrospective(OLDEST_WITH_LARGEST_ID, SPRINT_1_ID, KEEP, null, null, null, OLDEST_AT),
        retrospective(OLDER_WITH_THIRD_ID, SPRINT_2_ID, KEEP, null, null, null, OLDER_AT),
        retrospective(NEWER_WITH_SMALLEST_ID, SPRINT_3_ID, KEEP, null, null, null, NEWER_AT),
        retrospective(NEWER_WITH_SECOND_ID, SPRINT_4_ID, KEEP, null, null, null, NEWER_AT));
    completeInDb(SPRINT_2_ID);
    completeInDb(SPRINT_4_ID);

    MvcResult result = get("/api/v1/retrospectives");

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
            RetrospectiveStatus.COMPLETED.name(),
            RetrospectiveStatus.RECORDED.name(),
            RetrospectiveStatus.COMPLETED.name(),
            RetrospectiveStatus.RECORDED.name());
    assertThat(elements)
        .extracting(element -> element.get("sprintId"))
        .containsExactly(
            idString(SPRINT_4_ID), idString(SPRINT_3_ID), idString(SPRINT_2_ID), idString(SPRINT_1_ID));
  }

  @Test
  @DisplayName("一覧の要素は、retrospectivesの全属性を持ち、IDは文字列、TryはJSONのtry、未入力の項目は null で返す（PO・SM・開発者のいないスプリントでも、操作者を指定せずに参照できる）")
  void shouldListRetrospectiveContent() throws Exception {
    saveAll(
        retrospective(
            NEWER_WITH_SMALLEST_ID, SPRINT_1_ID, KEEP, PROBLEM, TRY, PARTICIPANT_COUNT, NEWER_AT),
        retrospective(OLDER_WITH_THIRD_ID, SPRINT_2_ID, KEEP, null, null, null, OLDER_AT));

    MvcResult result = get("/api/v1/retrospectives");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID), idString(OLDER_WITH_THIRD_ID)));
    assertThat(elements).hasSize(2);
    Map<String, Object> allItems = elements.get(0);
    assertThat(allItems.get("id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(allItems.get("sprintId")).isEqualTo(idString(SPRINT_1_ID));
    assertThat(allItems.get("heldAt")).isEqualTo("2026-12-14T15:00:00");
    assertThat(allItems.get("keep")).isEqualTo(KEEP);
    assertThat(allItems.get("problem")).isEqualTo(PROBLEM);
    assertThat(allItems.get("try")).isEqualTo(TRY);
    assertThat(allItems.get("participantCount")).isEqualTo(PARTICIPANT_COUNT);
    assertThat(allItems.get("status")).isEqualTo(RetrospectiveStatus.RECORDED.name());
    assertThat(allItems.get("createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(allItems.get("createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(allItems.get("updatedAt")).isEqualTo("2026-12-13T10:30:00");
    Map<String, Object> keepOnly = elements.get(1);
    assertThat(keepOnly.get("id")).isEqualTo(idString(OLDER_WITH_THIRD_ID));
    assertThat(keepOnly.get("problem")).isNull();
    assertThat(keepOnly.get("try")).isNull();
    assertThat(keepOnly.get("participantCount")).isNull();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだレトロスペクティブをスプリントのIDで参照すると、操作者を指定しなくても200でそのスプリントの1件の全属性を返す")
  void shouldReturnSelectedRetrospective() throws Exception {
    // 別のスプリントのレトロスペクティブも保存し、指定したスプリントのレトロスペクティブだけを返すことを確かめる。
    // レトロスペクティブの ID とスプリントの ID が同じ値にならないため、ID を取り違えて照会すると 404 になる
    saveAll(
        retrospective(NEWER_WITH_SECOND_ID, SPRINT_1_ID, KEEP, null, null, null, NEWER_AT),
        retrospective(
            NEWER_WITH_SMALLEST_ID, SPRINT_2_ID, KEEP, PROBLEM, TRY, PARTICIPANT_COUNT, OLDER_AT));

    MvcResult result = get(detailPath(SPRINT_2_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.sprintId")).isEqualTo(idString(SPRINT_2_ID));
    assertThat(JsonPath.<Object>read(json, "$.heldAt")).isEqualTo("2026-12-14T15:00:00");
    assertThat(JsonPath.<Object>read(json, "$.keep")).isEqualTo(KEEP);
    assertThat(JsonPath.<Object>read(json, "$.problem")).isEqualTo(PROBLEM);
    assertThat(JsonPath.<Object>read(json, "$.try")).isEqualTo(TRY);
    assertThat(JsonPath.<Object>read(json, "$.participantCount")).isEqualTo(PARTICIPANT_COUNT);
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(RetrospectiveStatus.RECORDED.name());
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-05T09:00:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-05T09:00:00");
  }

  @Test
  @DisplayName("完了の状態のレトロスペクティブを参照すると、200で状態をそのコード値で返す")
  void shouldReturnCompletedRetrospective() throws Exception {
    saveAll(retrospective(NEWER_WITH_SMALLEST_ID, SPRINT_1_ID, KEEP, null, null, null, NEWER_AT));
    completeInDb(SPRINT_1_ID);

    MvcResult result = get(detailPath(SPRINT_1_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.problem")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.try")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.participantCount")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(RetrospectiveStatus.COMPLETED.name());
  }

  @Test
  @DisplayName("参照（一覧・詳細）の前後で、レトロスペクティブの行の状態・version・更新日時は変わらず、レトロスペクティブのイベント（EVT-AD-011）も発行しない")
  void shouldNotChangeRetrospectiveWhenViewed() throws Exception {
    saveAll(retrospective(NEWER_WITH_SMALLEST_ID, SPRINT_1_ID, KEEP, null, null, null, NEWER_AT));
    Map<String, Object> before = rowOf(SPRINT_1_ID);

    MvcResult listResult = get("/api/v1/retrospectives");
    MvcResult detailResult = get(detailPath(SPRINT_1_ID));
    entityManager.flush();

    assertThat(listResult.getResponse().getStatus()).isEqualTo(200);
    assertThat(detailResult.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> after = rowOf(SPRINT_1_ID);
    assertThat(after.get("status"))
        .isEqualTo(RetrospectiveStatus.RECORDED.name())
        .isEqualTo(before.get("status"));
    assertThat(after.get("version")).isEqualTo(before.get("version"));
    assertThat(after.get("updated_at")).isEqualTo(before.get("updated_at"));
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("レトロスペクティブのないスプリントのIDを指定すると、レトロスペクティブが見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForSprintWithoutRetrospective() throws Exception {
    // 別のスプリントにはレトロスペクティブがある状態で、指定したスプリントだけで照会することを確かめる
    saveAll(retrospective(NEWER_WITH_SMALLEST_ID, SPRINT_1_ID, KEEP, null, null, null, NEWER_AT));

    MvcResult result = get(detailPath(SPRINT_2_ID));

    assertProblem(result, 404);
    // 経路がない場合も 404 の Problem Details になるため、レトロスペクティブが見つからない例外から作った応答であることを detail で区別する
    assertThat(detailOf(result))
        .isEqualTo(NotFoundExceptions.retrospectiveOf(SPRINT_2_ID).getMessage());
  }

  @Test
  @DisplayName("数値でないスプリントのIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericSprintId() throws Exception {
    MvcResult result = get("/api/v1/sprints/abc/retrospective");

    assertProblem(result, 400);
  }
}
