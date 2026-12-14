package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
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
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノートの参照（UC-AD-006）の統合テスト。
 *
 * <p>releases に保存した計画と release_notes に保存したリリースノートを、参照 API（一覧・リリース計画ごとの詳細）から実 DB を通して
 * 確かめる。参照は UC-AD-006 の関連アクター（ACT-01 従業員・ACT-05 トラッキング担当を含む）の全員に許すため、計画は productDiscovery
 * に存在しないプロダクト ID（PO も開発者もいない）で作り、操作者を指定せずに参照できることを確かめる。
 *
 * <p>一覧は全件を返すため、ほかのテストが残した行の影響を受けないよう、このテストで作った ID だけに絞って順序と内容を確かめる。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("リリースノートの参照の統合テスト（UC-AD-006）")
class ViewReleaseNoteMediumTest {

  // productDiscovery に存在しないプロダクト ID。参照がプロダクトでの役割を判定しないことを確かめるために使う
  private static final SnowflakeId PRODUCT_WITHOUT_TEAM_ID = SnowflakeId.of(7_779_001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7_779_101L);

  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(7_779_201L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(7_779_202L);
  private static final SnowflakeId PLAN_C_ID = SnowflakeId.of(7_779_203L);
  private static final SnowflakeId PLAN_WITHOUT_NOTE_ID = SnowflakeId.of(7_779_204L);

  private static final LocalDateTime OLDER_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime NEWER_AT = LocalDateTime.of(2026, 12, 13, 10, 30);
  private static final LocalDateTime PUBLISHED_AT = LocalDateTime.of(2026, 12, 14, 9, 0);

  // ID の大小と作成日時の新旧を逆にし、ID だけで並べる誤り・ID を昇順にする誤り・並び順を指定しない誤りを区別する
  private static final SnowflakeId OLDEST_WITH_LARGEST_ID = SnowflakeId.of(7_779_330L);
  private static final SnowflakeId NEWER_WITH_SMALLEST_ID = SnowflakeId.of(7_779_310L);
  private static final SnowflakeId NEWER_WITH_MIDDLE_ID = SnowflakeId.of(7_779_320L);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ReleasePlanRepository releasePlanRepository;
  @Autowired private ReleaseNoteRepository releaseNoteRepository;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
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
            OLDER_AT));
    entityManager.flush();
  }

  private void saveNote(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String changes,
      @Nullable String knownIssues,
      @Nullable String upgradeInstructions,
      LocalDateTime createdAt) {
    releaseNoteRepository.saveAndFlush(
        ReleaseNote.create(
            id, releasePlanId, changes, knownIssues, upgradeInstructions, CREATED_BY, createdAt));
  }

  /**
   * リリースノートを公開済みにする。公開の操作は UC-AD-006 の範囲外のため DB の行を直接書き換え、参照が DB から読み直すよう永続化
   * コンテキストを空にする。
   */
  private void publishNoteInDb(SnowflakeId releasePlanId) {
    jdbcTemplate.update(
        "UPDATE undecided_ag.release_notes SET status = 'PUBLISHED', published_at = ?"
            + " WHERE release_plan_id = ?",
        Timestamp.valueOf(PUBLISHED_AT),
        releasePlanId.value());
    entityManager.clear();
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static String idString(SnowflakeId id) {
    return String.valueOf(id.value());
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

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は200で、保存したリリースノートを作成日時の降順・同じ時刻ならIDの降順で返す")
  void shouldListNotesNewestFirstThenByIdDescending() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    savePlan(PLAN_C_ID, "2027年3月リリース", "1.4.0");
    saveNote(OLDEST_WITH_LARGEST_ID, PLAN_A_ID, "変更A", null, null, OLDER_AT);
    saveNote(NEWER_WITH_SMALLEST_ID, PLAN_B_ID, "変更B", null, null, NEWER_AT);
    saveNote(NEWER_WITH_MIDDLE_ID, PLAN_C_ID, "変更C", null, null, NEWER_AT);

    MvcResult result = get("/api/v1/release-notes");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(
            result,
            Set.of(
                idString(OLDEST_WITH_LARGEST_ID),
                idString(NEWER_WITH_SMALLEST_ID),
                idString(NEWER_WITH_MIDDLE_ID)));
    assertThat(elements)
        .extracting(element -> element.get("id"))
        .containsExactly(
            idString(NEWER_WITH_MIDDLE_ID),
            idString(NEWER_WITH_SMALLEST_ID),
            idString(OLDEST_WITH_LARGEST_ID));
  }

  @Test
  @DisplayName("一覧の要素は、release_notesの内容と、そのノートの計画のリリース名・バージョンを持ち、IDは文字列で返す（PO・開発者のいないプロダクトでも、操作者を指定せずに参照できる）")
  void shouldListNoteContentWithReleaseNameAndVersion() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveNote(
        NEWER_WITH_SMALLEST_ID,
        PLAN_A_ID,
        "ログイン画面を改善した",
        "Safari で表示が崩れる",
        "キャッシュを削除する",
        NEWER_AT);
    saveNote(OLDEST_WITH_LARGEST_ID, PLAN_B_ID, "検索を高速化した", null, null, OLDER_AT);

    MvcResult result = get("/api/v1/release-notes");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(
            result, Set.of(idString(NEWER_WITH_SMALLEST_ID), idString(OLDEST_WITH_LARGEST_ID)));
    assertThat(elements).hasSize(2);
    Map<String, Object> first = elements.get(0);
    assertThat(first.get("id")).isEqualTo(idString(NEWER_WITH_SMALLEST_ID));
    assertThat(first.get("releasePlanId")).isEqualTo(idString(PLAN_A_ID));
    assertThat(first.get("releaseName")).isEqualTo("2027年1月リリース");
    assertThat(first.get("targetVersion")).isEqualTo("1.2.0");
    assertThat(first.get("changes")).isEqualTo("ログイン画面を改善した");
    assertThat(first.get("knownIssues")).isEqualTo("Safari で表示が崩れる");
    assertThat(first.get("upgradeInstructions")).isEqualTo("キャッシュを削除する");
    assertThat(first.get("status")).isEqualTo("DRAFT");
    assertThat(first.get("publishedAt")).isNull();
    assertThat(first.get("createdBy")).isEqualTo(idString(CREATED_BY));
    assertThat(first.get("createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(first.get("updatedAt")).isEqualTo("2026-12-13T10:30:00");
    Map<String, Object> second = elements.get(1);
    assertThat(second.get("releasePlanId")).isEqualTo(idString(PLAN_B_ID));
    assertThat(second.get("releaseName")).isEqualTo("2027年2月リリース");
    assertThat(second.get("targetVersion")).isEqualTo("1.3.0");
    assertThat(second.get("knownIssues")).isNull();
    assertThat(second.get("upgradeInstructions")).isNull();
  }

  @Test
  @DisplayName("公開済みのリリースノートも一覧に含め、状態と公開日時を返す（状態で絞り込まない）")
  void shouldListPublishedNote() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveNote(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "ログイン画面を改善した", null, null, NEWER_AT);
    publishNoteInDb(PLAN_A_ID);

    MvcResult result = get("/api/v1/release-notes");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    List<Map<String, Object>> elements =
        elementsOf(result, Set.of(idString(NEWER_WITH_SMALLEST_ID)));
    assertThat(elements).hasSize(1);
    assertThat(elements.get(0).get("status")).isEqualTo("PUBLISHED");
    assertThat(elements.get(0).get("publishedAt")).isEqualTo("2026-12-14T09:00:00");
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだリリースノートをリリース計画のIDで参照すると、操作者を指定しなくても200でその計画のノートとリリース名・バージョンを返す")
  void shouldReturnNoteOfSelectedPlan() throws Exception {
    // 別の計画のノートも保存し、指定した計画のノートだけを返すことを確かめる
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    savePlan(PLAN_B_ID, "2027年2月リリース", "1.3.0");
    saveNote(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "変更A", null, null, NEWER_AT);
    saveNote(
        OLDEST_WITH_LARGEST_ID,
        PLAN_B_ID,
        "検索を高速化した",
        "大量データで遅い",
        "インデックスを再作成する",
        OLDER_AT);

    MvcResult result = get("/api/v1/release-plans/" + idString(PLAN_B_ID) + "/release-note");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo(idString(OLDEST_WITH_LARGEST_ID));
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo(idString(PLAN_B_ID));
    assertThat(JsonPath.<Object>read(json, "$.releaseName")).isEqualTo("2027年2月リリース");
    assertThat(JsonPath.<Object>read(json, "$.targetVersion")).isEqualTo("1.3.0");
    assertThat(JsonPath.<Object>read(json, "$.changes")).isEqualTo("検索を高速化した");
    assertThat(JsonPath.<Object>read(json, "$.knownIssues")).isEqualTo("大量データで遅い");
    assertThat(JsonPath.<Object>read(json, "$.upgradeInstructions")).isEqualTo("インデックスを再作成する");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DRAFT");
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo(idString(CREATED_BY));
  }

  @Test
  @DisplayName("公開済みのリリースノートも詳細を参照でき、状態と公開日時を返す")
  void shouldReturnPublishedNote() throws Exception {
    savePlan(PLAN_A_ID, "2027年1月リリース", "1.2.0");
    saveNote(NEWER_WITH_SMALLEST_ID, PLAN_A_ID, "ログイン画面を改善した", null, null, NEWER_AT);
    publishNoteInDb(PLAN_A_ID);

    MvcResult result = get("/api/v1/release-plans/" + idString(PLAN_A_ID) + "/release-note");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("PUBLISHED");
    assertThat(JsonPath.<Object>read(json, "$.publishedAt")).isEqualTo("2026-12-14T09:00:00");
  }

  @Test
  @DisplayName("存在しないリリース計画のIDで参照すると、404のProblem Detailsを返す")
  void shouldReturnNotFoundForMissingPlan() throws Exception {
    MvcResult result = get("/api/v1/release-plans/7779999/release-note");

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("リリースノートのないリリース計画のIDで参照すると、404のProblem Detailsを返す")
  void shouldReturnNotFoundForPlanWithoutNote() throws Exception {
    savePlan(PLAN_WITHOUT_NOTE_ID, "2027年4月リリース", "1.5.0");

    MvcResult result =
        get("/api/v1/release-plans/" + idString(PLAN_WITHOUT_NOTE_ID) + "/release-note");

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("数値でないリリース計画のIDで参照すると、400のProblem Detailsを返す")
  void shouldReturnBadRequestForNonNumericId() throws Exception {
    MvcResult result = get("/api/v1/release-plans/abc/release-note");

    assertProblem(result, 400);
  }
}
