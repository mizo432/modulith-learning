package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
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
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクションの参照系API（UC-AD-021 改善アクションを参照する）のテスト。
 *
 * <p>例外ハンドラ（{@link ReleasePlanExceptionHandler}）を組み込み、404・400 が RFC 9457（Problem Details）になることを確かめる。
 * 例外ハンドラは対象のコントローラーを限定しているため、新しいコントローラーが対象に含まれていなければこのテストは失敗する。
 * 操作者を指定せずに参照できること（役割で絞り込まないこと、UC-AD-021 関連アクター・制約1）も、要求に操作者を含めずに確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ImprovementActionQueryControllerのテスト（UC-AD-021 改善アクションを参照する）")
class ImprovementActionQueryControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RETROSPECTIVE_A_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId RETROSPECTIVE_B_ID = SnowflakeId.of(9002L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId NOT_STARTED_ID = SnowflakeId.of(9701L);
  private static final SnowflakeId IN_PROGRESS_ID = SnowflakeId.of(9702L);

  private static final String PROGRESS = "初週は3日だけ輪番が回った";

  @Mock private ImprovementActionQueryService improvementActionQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new ImprovementActionQueryController(improvementActionQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** 記録したままの未着手の改善アクション（レトロスペクティブ A、進捗は未入力）。 */
  private static ImprovementAction notStarted() {
    return ImprovementAction.record(
        NOT_STARTED_ID,
        RETROSPECTIVE_A_ID,
        "朝会の短縮",
        "デイリースクラムを15分以内に終える",
        "佐藤一郎",
        LocalDate.of(2027, 2, 1),
        CREATED_BY,
        LocalDateTime.of(2026, 12, 14, 10, 0));
  }

  /** 進捗を入力して実行中にした改善アクション（レトロスペクティブ B）。 */
  private static ImprovementAction inProgress() {
    ImprovementAction action =
        ImprovementAction.record(
            IN_PROGRESS_ID,
            RETROSPECTIVE_B_ID,
            "レビュー担当の輪番制",
            "毎朝のデイリースクラムでレビュー担当を1人決める",
            "山田太郎",
            LocalDate.of(2027, 1, 15),
            CREATED_BY,
            LocalDateTime.of(2026, 12, 1, 9, 30));
    action.update(PROGRESS, ImprovementActionStatus.IN_PROGRESS, LocalDateTime.of(2026, 12, 8, 11, 0));
    return action;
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
  @DisplayName("一覧は、操作者を指定しなくても200で、サービスが返した改善アクションをその順のまま返す")
  void shouldListImprovementActionsInServiceOrder() throws Exception {
    // サービスが返す順と ID の大小を揃えず、コントローラが並べ替えたりレトロスペクティブで絞ったりしないことを確かめる
    when(improvementActionQueryService.findAll()).thenReturn(List.of(inProgress(), notStarted()));

    MvcResult result = get("/api/v1/improvement-actions");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$[*].id")).containsExactly("9702", "9701");
    assertThat(JsonPath.<List<Object>>read(json, "$[*].retrospectiveId"))
        .containsExactly("9002", "9001");
    assertThat(JsonPath.<List<Object>>read(json, "$[*].status"))
        .containsExactly(
            ImprovementActionStatus.IN_PROGRESS.name(), ImprovementActionStatus.NOT_STARTED.name());
  }

  @Test
  @DisplayName("一覧の各要素は、改善アクションの全属性を持ち（IDは文字列）、未入力の進捗は null で返す")
  void shouldListAllAttributesOfEachImprovementAction() throws Exception {
    when(improvementActionQueryService.findAll()).thenReturn(List.of(inProgress(), notStarted()));

    MvcResult result = get("/api/v1/improvement-actions");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$[0].id")).isEqualTo("9702");
    assertThat(JsonPath.<Object>read(json, "$[0].retrospectiveId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$[0].name")).isEqualTo("レビュー担当の輪番制");
    assertThat(JsonPath.<Object>read(json, "$[0].content"))
        .isEqualTo("毎朝のデイリースクラムでレビュー担当を1人決める");
    assertThat(JsonPath.<Object>read(json, "$[0].assignee")).isEqualTo("山田太郎");
    assertThat(JsonPath.<Object>read(json, "$[0].dueDate")).isEqualTo("2027-01-15");
    assertThat(JsonPath.<Object>read(json, "$[0].status"))
        .isEqualTo(ImprovementActionStatus.IN_PROGRESS.name());
    assertThat(JsonPath.<Object>read(json, "$[0].progress")).isEqualTo(PROGRESS);
    assertThat(JsonPath.<Object>read(json, "$[0].createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$[0].createdAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$[0].updatedAt")).isEqualTo("2026-12-08T11:00:00");
    assertThat(JsonPath.<Object>read(json, "$[1].id")).isEqualTo("9701");
    assertThat(JsonPath.<Object>read(json, "$[1].progress")).isNull();
  }

  @Test
  @DisplayName("改善アクションが1件もないとき、一覧は200で空の配列を返す")
  void shouldReturnEmptyListWhenNoImprovementActions() throws Exception {
    when(improvementActionQueryService.findAll()).thenReturn(List.of());

    MvcResult result = get("/api/v1/improvement-actions");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだ改善アクションをレトロスペクティブのIDと改善アクションのIDで参照すると、操作者を指定しなくても200でその1件の全属性を返す（IDは文字列）")
  void shouldReturnSelectedImprovementAction() throws Exception {
    when(improvementActionQueryService.getByRetrospectiveIdAndId(RETROSPECTIVE_B_ID, IN_PROGRESS_ID))
        .thenReturn(inProgress());

    MvcResult result = get("/api/v1/retrospectives/9002/improvement-actions/9702");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9702");
    assertThat(JsonPath.<Object>read(json, "$.retrospectiveId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$.name")).isEqualTo("レビュー担当の輪番制");
    assertThat(JsonPath.<Object>read(json, "$.content"))
        .isEqualTo("毎朝のデイリースクラムでレビュー担当を1人決める");
    assertThat(JsonPath.<Object>read(json, "$.assignee")).isEqualTo("山田太郎");
    assertThat(JsonPath.<Object>read(json, "$.dueDate")).isEqualTo("2027-01-15");
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(ImprovementActionStatus.IN_PROGRESS.name());
    assertThat(JsonPath.<Object>read(json, "$.progress")).isEqualTo(PROGRESS);
    assertThat(JsonPath.<Object>read(json, "$.createdBy")).isEqualTo("8001");
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-01T09:30:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-08T11:00:00");
  }

  @Test
  @DisplayName("進捗が未入力の改善アクションを参照すると、200で進捗を null で返す")
  void shouldReturnSelectedImprovementActionWithoutProgress() throws Exception {
    when(improvementActionQueryService.getByRetrospectiveIdAndId(RETROSPECTIVE_A_ID, NOT_STARTED_ID))
        .thenReturn(notStarted());

    MvcResult result = get("/api/v1/retrospectives/9001/improvement-actions/9701");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9701");
    assertThat(JsonPath.<Object>read(json, "$.retrospectiveId")).isEqualTo("9001");
    assertThat(JsonPath.<Object>read(json, "$.status"))
        .isEqualTo(ImprovementActionStatus.NOT_STARTED.name());
    assertThat(JsonPath.<Object>read(json, "$.progress")).isNull();
  }

  @Test
  @DisplayName("改善アクションがレトロスペクティブに存在しない（別のレトロスペクティブに属する場合を含む）とき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenImprovementActionMissing() throws Exception {
    when(improvementActionQueryService.getByRetrospectiveIdAndId(RETROSPECTIVE_A_ID, IN_PROGRESS_ID))
        .thenThrow(NotFoundExceptions.improvementActionOf(RETROSPECTIVE_A_ID, IN_PROGRESS_ID));

    MvcResult result = get("/api/v1/retrospectives/9001/improvement-actions/9702");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(
            NotFoundExceptions.improvementActionOf(RETROSPECTIVE_A_ID, IN_PROGRESS_ID).getMessage());
  }

  @Test
  @DisplayName("レトロスペクティブが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenRetrospectiveMissing() throws Exception {
    when(improvementActionQueryService.getByRetrospectiveIdAndId(RETROSPECTIVE_A_ID, NOT_STARTED_ID))
        .thenThrow(NotFoundExceptions.retrospective(RETROSPECTIVE_A_ID));

    MvcResult result = get("/api/v1/retrospectives/9001/improvement-actions/9701");

    assertProblem(result, 404, "Not Found");
    assertThat(JsonPath.<Object>read(result.getResponse().getContentAsString(), "$.detail"))
        .isEqualTo(NotFoundExceptions.retrospective(RETROSPECTIVE_A_ID).getMessage());
  }

  @Test
  @DisplayName("レトロスペクティブのIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenRetrospectiveIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/retrospectives/abc/improvement-actions/9701");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(improvementActionQueryService);
  }

  @Test
  @DisplayName("改善アクションのIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenImprovementActionIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/retrospectives/9001/improvement-actions/abc");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(improvementActionQueryService);
  }
}
