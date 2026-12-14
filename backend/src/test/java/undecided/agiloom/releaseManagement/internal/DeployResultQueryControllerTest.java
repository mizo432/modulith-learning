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
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デプロイ結果の参照系API（UC-AD-008 デプロイ結果を参照する）のテスト。
 *
 * <p>例外ハンドラ（{@link ReleasePlanExceptionHandler}）を組み込み、404・400 が RFC 9457（Problem Details）になることを確かめる。
 * 例外ハンドラは対象のコントローラーを限定しているため、新しいコントローラーが対象に含まれていなければこのテストは失敗する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("DeployResultQueryControllerのテスト（UC-AD-008 デプロイ結果を参照する）")
class DeployResultQueryControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PLAN_A_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PLAN_B_ID = SnowflakeId.of(9002L);
  private static final SnowflakeId EXECUTOR_A_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId EXECUTOR_B_ID = SnowflakeId.of(8004L);
  private static final SnowflakeId SUCCESS_ID = SnowflakeId.of(9201L);
  private static final SnowflakeId ROLLBACK_ID = SnowflakeId.of(9202L);
  private static final SnowflakeId FAILED_ID = SnowflakeId.of(9203L);
  private static final SnowflakeId DEPLOYING_ID = SnowflakeId.of(9204L);

  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime FINISHED_AT = LocalDateTime.of(2026, 12, 14, 10, 7);
  private static final LocalDateTime ROLLED_BACK_AT = LocalDateTime.of(2026, 12, 14, 10, 30);

  @Mock private DeployResultQueryService deployResultQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new DeployResultQueryController(deployResultQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  private static DeployResult succeeded() {
    DeployResult result =
        DeployResult.start(
            SUCCESS_ID,
            PLAN_A_ID,
            "本番",
            "1.3.0",
            "1.2.0 のイメージを再デプロイする",
            EXECUTOR_A_ID,
            STARTED_AT);
    result.succeed(FINISHED_AT);
    return result;
  }

  private static DeployResult rolledBack() {
    DeployResult result =
        DeployResult.start(
            ROLLBACK_ID,
            PLAN_B_ID,
            "ステージング",
            "1.2.0",
            "1.1.0 のイメージを再デプロイする",
            EXECUTOR_B_ID,
            STARTED_AT);
    result.fail("ヘルスチェックがタイムアウトした", FINISHED_AT);
    result.rollback(ROLLED_BACK_AT);
    return result;
  }

  private static DeployResult failed() {
    DeployResult result =
        DeployResult.start(FAILED_ID, PLAN_A_ID, "ステージング", "1.3.0", null, EXECUTOR_A_ID, STARTED_AT);
    result.fail("イメージを取得できなかった", FINISHED_AT);
    return result;
  }

  private static DeployResult deploying() {
    return DeployResult.start(DEPLOYING_ID, PLAN_B_ID, "開発", "1.4.0", null, EXECUTOR_B_ID, STARTED_AT);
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
  @DisplayName("一覧は、操作者を指定しなくても200で、サービスが返した4つの状態のデプロイ結果をその順のまま返す")
  void shouldListDeployResultsInServiceOrder() throws Exception {
    // サービスが返す順と ID の大小を揃えず、コントローラが並べ替えたり状態で絞ったりしないことを確かめる
    when(deployResultQueryService.findAll())
        .thenReturn(List.of(rolledBack(), deploying(), succeeded(), failed()));

    MvcResult result = get("/api/v1/deploy-results");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<List<Object>>read(json, "$[*].id"))
        .containsExactly("9202", "9204", "9201", "9203");
    assertThat(JsonPath.<List<Object>>read(json, "$[*].status"))
        .containsExactly("ROLLBACK", "DEPLOYING", "SUCCESS", "FAILED");
  }

  @Test
  @DisplayName("一覧の各要素は、INF-AD-03の全属性と計画のIDを持ち（IDは文字列）、未設定の任意項目はnullで返す")
  void shouldListAllAttributesOfEachDeployResult() throws Exception {
    when(deployResultQueryService.findAll()).thenReturn(List.of(rolledBack(), deploying()));

    MvcResult result = get("/api/v1/deploy-results");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$[0].id")).isEqualTo("9202");
    assertThat(JsonPath.<Object>read(json, "$[0].releasePlanId")).isEqualTo("9002");
    assertThat(JsonPath.<Object>read(json, "$[0].environment")).isEqualTo("ステージング");
    assertThat(JsonPath.<Object>read(json, "$[0].deployVersion")).isEqualTo("1.2.0");
    assertThat(JsonPath.<Object>read(json, "$[0].rollbackProcedure"))
        .isEqualTo("1.1.0 のイメージを再デプロイする");
    assertThat(JsonPath.<Object>read(json, "$[0].status")).isEqualTo("ROLLBACK");
    assertThat(JsonPath.<Object>read(json, "$[0].startedAt")).isEqualTo("2026-12-14T10:00:00");
    assertThat(JsonPath.<Object>read(json, "$[0].finishedAt")).isEqualTo("2026-12-14T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$[0].errorMessage")).isEqualTo("ヘルスチェックがタイムアウトした");
    assertThat(JsonPath.<Object>read(json, "$[0].executedBy")).isEqualTo("8004");
    assertThat(JsonPath.<Object>read(json, "$[0].createdAt")).isEqualTo("2026-12-14T10:00:00");
    assertThat(JsonPath.<Object>read(json, "$[0].updatedAt")).isEqualTo("2026-12-14T10:30:00");
    assertThat(JsonPath.<Object>read(json, "$[1].id")).isEqualTo("9204");
    assertThat(JsonPath.<Object>read(json, "$[1].status")).isEqualTo("DEPLOYING");
    assertThat(JsonPath.<Object>read(json, "$[1].rollbackProcedure")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].finishedAt")).isNull();
    assertThat(JsonPath.<Object>read(json, "$[1].errorMessage")).isNull();
  }

  @Test
  @DisplayName("デプロイ結果が1件もないとき、一覧は200で空の配列を返す")
  void shouldReturnEmptyListWhenNoDeployResults() throws Exception {
    when(deployResultQueryService.findAll()).thenReturn(List.of());

    MvcResult result = get("/api/v1/deploy-results");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(JsonPath.<List<Object>>read(result.getResponse().getContentAsString(), "$"))
        .isEmpty();
  }

  // ---- 詳細（基本フロー3・4） ----

  @Test
  @DisplayName("一覧で選んだデプロイ結果をIDで参照すると、操作者を指定しなくても200でその1件の全属性を返す（IDは文字列）")
  void shouldReturnSelectedDeployResult() throws Exception {
    when(deployResultQueryService.getById(SUCCESS_ID)).thenReturn(succeeded());

    MvcResult result = get("/api/v1/deploy-results/9201");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9201");
    assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
    assertThat(JsonPath.<Object>read(json, "$.environment")).isEqualTo("本番");
    assertThat(JsonPath.<Object>read(json, "$.deployVersion")).isEqualTo("1.3.0");
    assertThat(JsonPath.<Object>read(json, "$.rollbackProcedure"))
        .isEqualTo("1.2.0 のイメージを再デプロイする");
    assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("SUCCESS");
    assertThat(JsonPath.<Object>read(json, "$.startedAt")).isEqualTo("2026-12-14T10:00:00");
    assertThat(JsonPath.<Object>read(json, "$.finishedAt")).isEqualTo("2026-12-14T10:07:00");
    assertThat(JsonPath.<Object>read(json, "$.errorMessage")).isNull();
    assertThat(JsonPath.<Object>read(json, "$.executedBy")).isEqualTo("8003");
    assertThat(JsonPath.<Object>read(json, "$.createdAt")).isEqualTo("2026-12-14T10:00:00");
    assertThat(JsonPath.<Object>read(json, "$.updatedAt")).isEqualTo("2026-12-14T10:07:00");
  }

  @Test
  @DisplayName("デプロイ結果が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFoundWhenDeployResultMissing() throws Exception {
    when(deployResultQueryService.getById(SUCCESS_ID))
        .thenThrow(NotFoundExceptions.deployResult(SUCCESS_ID));

    MvcResult result = get("/api/v1/deploy-results/9201");

    assertProblem(result, 404, "Not Found");
  }

  @Test
  @DisplayName("デプロイ結果のIDが数値でないとき、400のProblem Detailsを返し、照会しない")
  void shouldReturnBadRequestWhenIdNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/deploy-results/abc");

    assertProblem(result, 400, "Bad Request");
    verifyNoInteractions(deployResultQueryService);
  }
}
