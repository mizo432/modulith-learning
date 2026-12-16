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
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionRecorded;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;
import undecided.agiloom.releaseManagement.spi.ImprovementActionUpdated;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクションの参照（UC-AD-021）の統合テスト。
 *
 * <p>improvement_actions に保存した改善アクションを、参照 API（一覧・詳細）から実 DB を通して確かめる。参照は UC-AD-021 の関連
 * アクター（ACT-01〜ACT-05）の全員に許し、前置条件は改善アクションの存在だけのため、レトロスペクティブは sprintExecution に存在
 * しないスプリントの ID（PO・SM・開発者もいない）で作り、操作者を指定せずに参照できることを確かめる（docs/plans/issue-794-plan.md
 * V1・V2）。参照は状態を変えず、イベントも発行しない（UC-AD-021 関連イベント「-」）ため、参照の前後で行の状態・version・更新日時が
 * 変わらないことと、EVT-AD-012（{@link ImprovementActionRecorded}）・EVT-AD-013（{@link ImprovementActionUpdated}）が発行され
 * ないことも確かめる。アプリケーションのコンテキストが起動し、例外ハンドラが新しいコントローラーに適用されることも確かめる。
 *
 * <p>実行中の状態は、保存前にドメインの更新（{@link ImprovementAction#update}）で作る。一覧は全件を返すため、ほかのテストが残した
 * 行の影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  ViewImprovementActionMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("改善アクションの参照の統合テスト（UC-AD-021）")
class ViewImprovementActionMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ViewImprovementActionEventRecorder viewImprovementActionEventRecorder() {
      return new ViewImprovementActionEventRecorder();
    }
  }

  static class ViewImprovementActionEventRecorder {
    @EventListener
    void on(ImprovementActionRecorded event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(ImprovementActionUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7_794_101L);

  // sprintExecution に存在しないスプリントの ID。参照がスプリントの存在やプロダクトでの役割を判定しないことを確かめるために使う
  private static final SnowflakeId SPRINT_A_ID = SnowflakeId.of(7_794_201L);
  private static final SnowflakeId SPRINT_B_ID = SnowflakeId.of(7_794_202L);
  private static final SnowflakeId RETROSPECTIVE_A_ID = SnowflakeId.of(7_794_251L);
  private static final SnowflakeId RETROSPECTIVE_B_ID = SnowflakeId.of(7_794_252L);
  // 保存しないレトロスペクティブの ID（レトロスペクティブが見つからない 404 の確認に使う）
  private static final SnowflakeId MISSING_RETROSPECTIVE_ID = SnowflakeId.of(7_794_299L);

  private static final LocalDateTime OLDEST_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 14, 11, 0);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する。
  // 状態は未着手・実行中を混ぜ、状態で絞り込む誤りを区別する。レトロスペクティブも A・B に分け、特定のレトロスペクティブに限る
  // 誤りを区別する
  private static final SnowflakeId OLDEST_WITH_LARGEST_ID = SnowflakeId.of(7_794_340L);
  private static final SnowflakeId OLDER_WITH_THIRD_ID = SnowflakeId.of(7_794_330L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_794_310L);
  private static final SnowflakeId NEWER_WITH_SECOND_ID = SnowflakeId.of(7_794_320L);

  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);
  private static final String PROGRESS = "初週は3日だけ輪番が回った";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private RetrospectiveRepository retrospectiveRepository;
  @Autowired private ImprovementActionRepository improvementActionRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    RECORDED_EVENTS.clear();
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    retrospectiveRepository.saveAndFlush(retrospective(RETROSPECTIVE_A_ID, SPRINT_A_ID));
    retrospectiveRepository.saveAndFlush(retrospective(RETROSPECTIVE_B_ID, SPRINT_B_ID));
  }

  private static Retrospective retrospective(SnowflakeId id, SnowflakeId sprintId) {
    return Retrospective.record(
        id,
        sprintId,
        LocalDateTime.of(2026, 11, 28, 15, 0),
        null,
        null,
        "レビュー担当を毎朝決める",
        null,
        CREATED_BY,
        LocalDateTime.of(2026, 11, 28, 16, 0));
  }

  /** 未着手の改善アクションを作る。アクション名は同一性の一意制約に触れないよう ID ごとに変える。 */
  private static ImprovementAction notStarted(
      SnowflakeId id, SnowflakeId retrospectiveId, LocalDateTime createdAt) {
    return ImprovementAction.record(
        id,
        retrospectiveId,
        "レビュー担当の輪番制 " + id.value(),
        CONTENT,
        ASSIGNEE,
        DUE_DATE,
        CREATED_BY,
        createdAt);
  }

  /** 進捗を入力して実行中にした改善アクションを作る。 */
  private static ImprovementAction inProgress(
      SnowflakeId id, SnowflakeId retrospectiveId, LocalDateTime createdAt) {
    ImprovementAction action = notStarted(id, retrospectiveId, createdAt);
    action.update(PROGRESS, ImprovementActionStatus.IN_PROGRESS, UPDATED_AT);
    return action;
  }

  /** 改善アクションを保存し、参照が DB から読み直すよう永続化コンテキストを空にする。 */
  private void saveAll(ImprovementAction... actions) {
    for (ImprovementAction action : actions) {
      improvementActionRepository.saveAndFlush(action);
    }
    entityManager.clear();
  }

  /**
   * レトロスペクティブで特定した改善アクションの行の、状態・進捗・version・更新日時を返す。テストのスキーマは Hibernate が生成し、
   * ID の列は BIGINT にならないため、レトロスペクティブの ID で行を特定する（UpdateImprovementActionMediumTest と同じ方法）。
   */
  private Map<String, Object> rowOf(SnowflakeId retrospectiveId) {
    return jdbcTemplate.queryForMap(
        "SELECT status, progress, version, updated_at FROM undecided_ag.improvement_actions"
            + " WHERE retrospective_id = ?",
        retrospectiveId.value());
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
  }

  private static String detailPath(String retrospectiveId, String improvementActionId) {
    return "/api/v1/retrospectives/" + retrospectiveId + "/improvement-actions/" + improvementActionId;
  }

  private static String detailPath(SnowflakeId retrospectiveId, SnowflakeId improvementActionId) {
    return detailPath(idString(retrospectiveId), idString(improvementActionId));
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
  @DisplayName("一覧は200で、全レトロスペクティブの未着手・実行中の改善アクションを絞り込まずに、作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListAllStatusesNewestFirstThenByIdDescending() throws Exception {
    saveAll(
        notStarted(OLDEST_WITH_LARGEST_ID, RETROSPECTIVE_A_ID, OLDEST_AT),
        inProgress(OLDER_WITH_THIRD_ID, RETROSPECTIVE_B_ID, OLDER_AT),
        notStarted(NEWER_WITH_SMALLEST_ID, RETROSPECTIVE_A_ID, NEWER_AT),
        inProgress(NEWER_WITH_SECOND_ID, RETROSPECTIVE_B_ID, NEWER_AT));

    MvcResult result = get("/api/v1/improvement-actions");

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
            ImprovementActionStatus.IN_PROGRESS.name(),
            ImprovementActionStatus.NOT_STARTED.name(),
            ImprovementActionStatus.IN_PROGRESS.name(),
            ImprovementActionStatus.NOT_STARTED.name());
    assertThat(elements)
        .extracting(element -> element.get("retrospectiveId"))
        .containsExactly(
            idString(RETROSPECTIVE_B_ID),
            idString(RETROSPECTIVE_A_ID),
            idString(RETROSPECTIVE_B_ID),
            idString(RETROSPECTIVE_A_ID));
  }

  @Test
  @DisplayName("一覧の要素は、improvement_actionsの全属性を持ち、IDは文字列、未入力の進捗は null で返す（PO・SM・開発者のいないスプリントのレトロスペクティブでも、操作者を指定せずに参照できる）")
  void shouldListImprovementActionContent() throws Exception {
    saveAll(
        inProgress(NEWER_WITH_SMALLEST_ID, RETROSPECTIVE_A_ID, NEWER_AT),
        notStarted(OLDER_WITH_THIRD_ID, RETROSPECTIVE_B_ID, OLDER_AT));

    MvcResult result = get("/api/v1/improvement-actions");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID), idString(OLDER_WITH_THIRD_ID)));
    assertThat(elements).hasSize(2);
    Map<String, Object> updated = elements.get(0);
    assertThat(updated.get("id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(updated.get("retrospectiveId")).isEqualTo(idString(RETROSPECTIVE_A_ID));
    assertThat(updated.get("name")).isEqualTo("レビュー担当の輪番制 " + NEWER_WITH_SMALLEST_ID.value());
    assertThat(updated.get("content")).isEqualTo(CONTENT);
    assertThat(updated.get("assignee")).isEqualTo(ASSIGNEE);
    assertThat(updated.get("dueDate")).isEqualTo("2027-01-15");
    assertThat(updated.get("status")).isEqualTo(ImprovementActionStatus.IN_PROGRESS.name());
    assertThat(updated.get("progress")).isEqualTo(PROGRESS);
    assertThat(updated.get("createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(updated.get("createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(updated.get("updatedAt")).isEqualTo("2026-12-14T11:00:00");
    Map<String, Object> recorded = elements.get(1);
    assertThat(recorded.get("id")).isEqualTo(idString(OLDER_WITH_THIRD_ID));
    assertThat(recorded.get("status")).isEqualTo(ImprovementActionStatus.NOT_STARTED.name());
    assertThat(recorded.get("progress")).isNull();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだ改善アクションをレトロスペクティブのIDと改善アクションのIDで参照すると、操作者を指定しなくても200でその1件の全属性を返す")
  void shouldReturnSelectedImprovementAction() throws Exception {
    // 同じレトロスペクティブと別のレトロスペクティブにも改善アクションを保存し、指定した 1 件だけを返すことを確かめる
    saveAll(
        notStarted(NEWER_WITH_SECOND_ID, RETROSPECTIVE_B_ID, NEWER_AT),
        inProgress(NEWER_WITH_SMALLEST_ID, RETROSPECTIVE_B_ID, OLDER_AT),
        notStarted(OLDEST_WITH_LARGEST_ID, RETROSPECTIVE_A_ID, OLDEST_AT));

    MvcResult result = get(detailPath(RETROSPECTIVE_B_ID, NEWER_WITH_SMALLEST_ID));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.retrospectiveId"))
        .isEqualTo(idString(RETROSPECTIVE_B_ID));
    assertThat(JsonPath.<Object>read(json, "$.name"))
        .isEqualTo("レビュー担当の輪番制 " + NEWER_WITH_SMALLEST_ID.value());
    assertThat(JsonPath.<Object>read(json, "$.content")).isEqualTo(CONTENT);
    assertThat(JsonPath.<Object>read(json, "$.assignee")).isEqualTo(ASSIGNEE);
    assertThat(JsonPath.<Object>read(json, "$.dueDate")).isEqualTo("2027-01-15");
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(ImprovementActionStatus.IN_PROGRESS.name());
    assertThat(JsonPath.<Object>read(json, "$.progress")).isEqualTo(PROGRESS);
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-05T09:00:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-14T11:00:00");
  }

  @Test
  @DisplayName("別のレトロスペクティブに属する改善アクションを、存在するレトロスペクティブの下で指定すると、改善アクションが見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForImprovementActionOfAnotherRetrospective() throws Exception {
    saveAll(notStarted(NEWER_WITH_SMALLEST_ID, RETROSPECTIVE_B_ID, NEWER_AT));

    MvcResult result = get(detailPath(RETROSPECTIVE_A_ID, NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 404);
    // 経路がない場合も 404 の Problem Details になるため、改善アクションが見つからない例外から作った応答であることを detail で区別する
    assertThat(detailOf(result))
        .isEqualTo(
            NotFoundExceptions.improvementActionOf(RETROSPECTIVE_A_ID, NEWER_WITH_SMALLEST_ID)
                .getMessage());
  }

  @Test
  @DisplayName("存在しないレトロスペクティブのIDを指定すると、レトロスペクティブが見つからない404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingRetrospective() throws Exception {
    saveAll(notStarted(NEWER_WITH_SMALLEST_ID, RETROSPECTIVE_A_ID, NEWER_AT));

    MvcResult result = get(detailPath(MISSING_RETROSPECTIVE_ID, NEWER_WITH_SMALLEST_ID));

    assertProblem(result, 404);
    assertThat(detailOf(result))
        .isEqualTo(NotFoundExceptions.retrospective(MISSING_RETROSPECTIVE_ID).getMessage());
  }

  @Test
  @DisplayName("数値でないレトロスペクティブのIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericRetrospectiveId() throws Exception {
    MvcResult result = get(detailPath("abc", idString(NEWER_WITH_SMALLEST_ID)));

    assertProblem(result, 400);
  }

  @Test
  @DisplayName("数値でない改善アクションのIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericImprovementActionId() throws Exception {
    MvcResult result = get(detailPath(idString(RETROSPECTIVE_A_ID), "abc"));

    assertProblem(result, 400);
  }

  @Test
  @DisplayName("参照（一覧・詳細）の前後で、改善アクションの行の状態・進捗・version・更新日時は変わらず、改善アクションのイベント（EVT-AD-012・EVT-AD-013）も発行しない")
  void shouldNotChangeImprovementActionWhenViewed() throws Exception {
    saveAll(inProgress(NEWER_WITH_SMALLEST_ID, RETROSPECTIVE_A_ID, NEWER_AT));
    Map<String, Object> before = rowOf(RETROSPECTIVE_A_ID);

    MvcResult listResult = get("/api/v1/improvement-actions");
    MvcResult detailResult = get(detailPath(RETROSPECTIVE_A_ID, NEWER_WITH_SMALLEST_ID));
    entityManager.flush();

    assertThat(listResult.getResponse().getStatus()).isEqualTo(200);
    assertThat(detailResult.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> after = rowOf(RETROSPECTIVE_A_ID);
    assertThat(after.get("status"))
        .isEqualTo(ImprovementActionStatus.IN_PROGRESS.name())
        .isEqualTo(before.get("status"));
    assertThat(after.get("progress")).isEqualTo(PROGRESS).isEqualTo(before.get("progress"));
    assertThat(after.get("version")).isEqualTo(before.get("version"));
    assertThat(after.get("updated_at")).isEqualTo(before.get("updated_at"));
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
