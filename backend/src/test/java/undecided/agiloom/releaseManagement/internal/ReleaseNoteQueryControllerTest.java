package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノートの参照系API（UC-AD-006 リリースノートを参照する）のテスト。
 *
 * <p>例外ハンドラ（{@link ReleasePlanExceptionHandler}）を組み込み、404・400 が RFC 9457（Problem Details）になることを確かめる。
 * 例外ハンドラは対象のコントローラーを限定しているため、新しいコントローラーが対象に含まれていなければこのテストは失敗する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReleaseNoteQueryControllerのテスト（UC-AD-006 リリースノートを参照する）")
class ReleaseNoteQueryControllerTest {

  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(9002L);

  @Mock private ReleaseNoteQueryService releaseNoteQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new ReleaseNoteQueryController(releaseNoteQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  private static ReleasePlan plan(SnowflakeId id, String name, String targetVersion) {
    return ReleasePlan.plan(
        id,
        SnowflakeId.of(1001L),
        name,
        targetVersion,
        LocalDate.of(2027, 1, 15),
        null,
        SnowflakeId.of(8001L),
        LocalDateTime.of(2026, 12, 1, 9, 0));
  }

  private static ReleaseNote note(
      long id,
      SnowflakeId releasePlanId,
      String changes,
      @Nullable String knownIssues,
      @Nullable String upgradeInstructions,
      long createdBy,
      LocalDateTime createdAt) {
    return ReleaseNote.create(
        SnowflakeId.of(id),
        releasePlanId,
        changes,
        knownIssues,
        upgradeInstructions,
        SnowflakeId.of(createdBy),
        createdAt);
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  // ---- 一覧（基本フロー2） ----

  @Test
  @DisplayName("一覧は、操作者を指定しなくても200でサービスが返した順のまま返し、各要素はリリースノートの内容と計画のリリース名・バージョンを持つ（IDは文字列）")
  void shouldListReleaseNotes() throws Exception {
    // サービスが返す順と ID の大小を逆にし、コントローラが並べ替えないことを確かめる
    ReleaseNoteView newer =
        new ReleaseNoteView(
            note(
                9101L,
                PLAN_A_ID,
                "ログイン画面を改善した",
                "Safari で表示が崩れる",
                "キャッシュを削除する",
                8001L,
                LocalDateTime.of(2026, 12, 13, 10, 30)),
            plan(PLAN_A_ID, "2027年2月リリース", "1.3.0"));
    ReleaseNoteView older =
        new ReleaseNoteView(
            note(
                9102L,
                PLAN_B_ID,
                "検索を高速化した",
                null,
                null,
                8002L,
                LocalDateTime.of(2026, 12, 1, 9, 0)),
            plan(PLAN_B_ID, "2027年1月リリース", "1.2.0"));
    when(releaseNoteQueryService.findAll()).thenReturn(List.of(newer, older));

    MvcResult result = get("/api/v1/release-notes");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$[*].id")).containsExactly("9101", "9102");
    assertThat(JsonPath.<Object>read(json, "$[0].releasePlanId")).isEqualTo("9001");
    assertThat(JsonPath.<Object>read(json, "$[0].releaseName")).isEqualTo("2027年2月リリース");
    assertThat(JsonPath.<Object>read(json, "$[0].targetVersion")).isEqualTo("1.3.0");
    assertThat(JsonPath.<Object>read(json, "$[0].changes")).isEqualTo("ログイン画面を改善した");
    assertThat(JsonPath.<Object>read(json, "$[0].knownIssues")).isEqualTo("Safari で表示が崩れる");
    assertThat(JsonPath.<Object>read(json, "$[0].upgradeInstructions")).isEqualTo("キャッシュを削除する");
    assertThat(JsonPath.<Object>read(json, "$[0].status")).isEqualTo("DRAFT");
    assertThat(JsonPath.<Object>read(json, "$[0].publishedAt")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[0].createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$[0].createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$[0].updatedAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$[1].releasePlanId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$[1].releaseName")).isEqualTo("2027年1月リリース");
    assertThat(JsonPath.<Object>read(json, "$[1].targetVersion")).isEqualTo("1.2.0");
    assertThat(JsonPath.<Object>read(json, "$[1].changes")).isEqualTo("検索を高速化した");
    assertThat(JsonPath.<Object>read(json, "$[1].knownIssues")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].upgradeInstructions")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].createdBy")).isEqualTo("8002");
  }

  @Test
  @DisplayName("リリースノートが1件もないとき、一覧は200で空の配列を返す")
  void shouldReturnEmptyListWhenNoNotes() throws Exception {
    when(releaseNoteQueryService.findAll()).thenReturn(List.of());

    MvcResult result = get("/api/v1/release-notes");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("リリース計画のリリースノートを、操作者を指定しなくても200で返し、計画のリリース名・バージョンを含む（IDは文字列）")
  void shouldReturnReleaseNoteOfReleasePlan() throws Exception {
    ReleaseNoteView view =
        new ReleaseNoteView(
            note(
                9101L,
                PLAN_A_ID,
                "ログイン画面を改善した",
                "Safari で表示が崩れる",
                "キャッシュを削除する",
                8001L,
                LocalDateTime.of(2026, 12, 13, 10, 30)),
            plan(PLAN_A_ID, "2027年2月リリース", "1.3.0"));
    when(releaseNoteQueryService.getByReleasePlanId(PLAN_A_ID)).thenReturn(view);

    MvcResult result = get("/api/v1/release-plans/9001/release-note");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9101");
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
    assertThat(JsonPath.<Object>read(json, "$.releaseName")).isEqualTo("2027年2月リリース");
    assertThat(JsonPath.<Object>read(json, "$.targetVersion")).isEqualTo("1.3.0");
    assertThat(JsonPath.<Object>read(json, "$.changes")).isEqualTo("ログイン画面を改善した");
    assertThat(JsonPath.<Object>read(json, "$.knownIssues")).isEqualTo("Safari で表示が崩れる");
    assertThat(JsonPath.<Object>read(json, "$.upgradeInstructions")).isEqualTo("キャッシュを削除する");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("DRAFT");
    assertThat(JsonPath.<Object>read(json, "$.publishedAt")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-13T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-13T10:30:00");
  }

  @Test
  @DisplayName("リリース計画が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenPlanMissing() throws Exception {
    when(releaseNoteQueryService.getByReleasePlanId(PLAN_A_ID))
        .thenThrow(NotFoundExceptions.releasePlan(PLAN_A_ID));

    MvcResult result = get("/api/v1/release-plans/9001/release-note");

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("リリース計画にリリースノートがないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenNoteMissing() throws Exception {
    when(releaseNoteQueryService.getByReleasePlanId(PLAN_A_ID))
        .thenThrow(NotFoundExceptions.releaseNoteOf(PLAN_A_ID));

    MvcResult result = get("/api/v1/release-plans/9001/release-note");

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("リリース計画のIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/release-plans/abc/release-note");

    assertProblem(result, 400);
    verifyNoInteractions(releaseNoteQueryService);
  }
}
