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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブの参照系API（UC-AD-018 レトロスペクティブを参照する）のテスト。
 *
 * <p>例外ハンドラ（{@link ReleasePlanExceptionHandler}）を組み込み、404・400 が RFC 9457（Problem Details）になることを確かめる。
 * 例外ハンドラは対象のコントローラーを限定しているため、新しいコントローラーが対象に含まれていなければこのテストは失敗する。
 * 操作者を指定せずに参照できること（役割で絞り込まないこと、UC-AD-018 関連アクター・制約1）も、要求に操作者を含めずに確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RetrospectiveQueryControllerのテスト（UC-AD-018 レトロスペクティブを参照する）")
class RetrospectiveQueryControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SPRINT_A_ID = SnowflakeId.of(9101L);
  private static final SnowflakeId SPRINT_B_ID = SnowflakeId.of(9102L);
  private static final SnowflakeId ALL_ITEMS_ID = SnowflakeId.of(9201L);
  private static final SnowflakeId KEEP_ONLY_ID = SnowflakeId.of(9202L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);

  private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 12, 14, 15, 0);
  private static final LocalDateTime ALL_ITEMS_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 30);
  private static final LocalDateTime KEEP_ONLY_CREATED_AT = LocalDateTime.of(2026, 12, 14, 16, 0);

  private static final String KEEP = "デイリースクラムを15分以内に終えられた";
  private static final String PROBLEM = "レビュー待ちのプルリクエストが滞留した";
  private static final String TRY = "レビュー担当を毎朝決める";

  @Mock private RetrospectiveQueryService retrospectiveQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new RetrospectiveQueryController(retrospectiveQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** Keep・Problem・Try・参加者数をすべて入力したレトロスペクティブ（スプリント B）。 */
  private static Retrospective allItems() {
    return Retrospective.record(
        ALL_ITEMS_ID, SPRINT_B_ID, HELD_AT, KEEP, PROBLEM, TRY, 6, CREATED_BY, ALL_ITEMS_CREATED_AT);
  }

  /** Keep だけを入力したレトロスペクティブ（スプリント A）。 */
  private static Retrospective keepOnly() {
    return Retrospective.record(
        KEEP_ONLY_ID, SPRINT_A_ID, HELD_AT, KEEP, null, null, null, CREATED_BY, KEEP_ONLY_CREATED_AT);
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
  @DisplayName("一覧は、操作者を指定しなくても200で、サービスが返したレトロスペクティブをその順のまま返す")
  void shouldListRetrospectivesInServiceOrder() throws Exception {
    // サービスが返す順と ID の大小を揃えず、コントローラが並べ替えたりスプリントで絞ったりしないことを確かめる
    when(retrospectiveQueryService.findAll()).thenReturn(List.of(keepOnly(), allItems()));

    MvcResult result = get("/api/v1/retrospectives");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$[*].id")).containsExactly("9202", "9201");
    assertThat(JsonPath.<List<Object>>read(json, "$[*].sprintId")).containsExactly("9101", "9102");
  }

  @Test
  @DisplayName("一覧の各要素は、レトロスペクティブの全属性とスプリントのIDを持ち（IDは文字列、TryはJSONのtry）、未入力の項目は null で返す")
  void shouldListAllAttributesOfEachRetrospective() throws Exception {
    when(retrospectiveQueryService.findAll()).thenReturn(List.of(allItems(), keepOnly()));

    MvcResult result = get("/api/v1/retrospectives");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$[0].id")).isEqualTo("9201");
    assertThat(JsonPath.<Object>read(json, "$[0].sprintId")).isEqualTo("9102");
    assertThat(JsonPath.<Object>read(json, "$[0].heldAt")).isEqualTo("2026-12-14T15:00:00");
    assertThat(JsonPath.<Object>read(json, "$[0].keep")).isEqualTo(KEEP);
    assertThat(JsonPath.<Object>read(json, "$[0].problem")).isEqualTo(PROBLEM);
    assertThat(JsonPath.<Object>read(json, "$[0].try")).isEqualTo(TRY);
    assertThat(JsonPath.<Object>read(json, "$[0].participantCount")).isEqualTo(6);
    assertThat(JsonPath.<Object>read(json, "$[0].status"))
        .isEqualTo(RetrospectiveStatus.RECORDED.name());
    assertThat(JsonPath.<Object>read(json, "$[0].createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$[0].createdAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$[0].updatedAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$[1].id")).isEqualTo("9202");
    assertThat(JsonPath.<Object>read(json, "$[1].problem")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].try")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].participantCount")).isNull();
  }

  @Test
  @DisplayName("レトロスペクティブが1件もないとき、一覧は200で空の配列を返す")
  void shouldReturnEmptyListWhenNoRetrospectives() throws Exception {
    when(retrospectiveQueryService.findAll()).thenReturn(List.of());

    MvcResult result = get("/api/v1/retrospectives");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだレトロスペクティブをスプリントのIDで参照すると、操作者を指定しなくても200でその1件の全属性を返す（IDは文字列）")
  void shouldReturnSelectedRetrospective() throws Exception {
    when(retrospectiveQueryService.getBySprintId(SPRINT_B_ID)).thenReturn(allItems());

    MvcResult result = get("/api/v1/sprints/9102/retrospective");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9201");
    assertThat(JsonPath.<Object>read(json, "$.sprintId")).isEqualTo("9102");
    assertThat(JsonPath.<Object>read(json, "$.heldAt")).isEqualTo("2026-12-14T15:00:00");
    assertThat(JsonPath.<Object>read(json, "$.keep")).isEqualTo(KEEP);
    assertThat(JsonPath.<Object>read(json, "$.problem")).isEqualTo(PROBLEM);
    assertThat(JsonPath.<Object>read(json, "$.try")).isEqualTo(TRY);
    assertThat(JsonPath.<Object>read(json, "$.participantCount")).isEqualTo(6);
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(RetrospectiveStatus.RECORDED.name());
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-01T09:30:00");
  }

  @Test
  @DisplayName("Keepだけを入力したレトロスペクティブを参照すると、200で未入力のProblem・Try・参加者数を null で返す")
  void shouldReturnSelectedRetrospectiveWithOptionalItemsMissing() throws Exception {
    when(retrospectiveQueryService.getBySprintId(SPRINT_A_ID)).thenReturn(keepOnly());

    MvcResult result = get("/api/v1/sprints/9101/retrospective");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9202");
    assertThat(JsonPath.<Object>read(json, "$.sprintId")).isEqualTo("9101");
    assertThat(JsonPath.<Object>read(json, "$.keep")).isEqualTo(KEEP);
    assertThat(JsonPath.<Object>read(json, "$.problem")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.try")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.participantCount")).isNull();
  }

  @Test
  @DisplayName("スプリントにレトロスペクティブが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenRetrospectiveMissing() throws Exception {
    when(retrospectiveQueryService.getBySprintId(SPRINT_A_ID))
        .thenThrow(NotFoundExceptions.retrospectiveOf(SPRINT_A_ID));

    MvcResult result = get("/api/v1/sprints/9101/retrospective");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.retrospectiveOf(SPRINT_A_ID).getMessage());
  }

  @Test
  @DisplayName("スプリントのIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenSprintIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/sprints/abc/retrospective");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(retrospectiveQueryService);
  }
}
