package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
 * デプロイ実行API（POST /api/v1/release-plans/{releasePlanId}/deploy-results）のテスト（UC-AD-007）。
 *
 * <p>例外の変換は既存の ReleasePlanExceptionHandler が担うため、同じハンドラーを standalone の MockMvc に設定し、RFC 9457
 * （application/problem+json）で返ることを確かめる。最大文字数は DeployResult の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("DeployResultCommandControllerのテスト（UC-AD-007 デプロイを実行する）")
class DeployResultCommandControllerTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId DEPLOY_RESULT_ID = SnowflakeId.of(9201L);
  private static final String ENVIRONMENT = "ステージング";
  private static final String DEPLOY_VERSION = "1.2.0";
  private static final String ROLLBACK_PROCEDURE = "1.1.0 のイメージを再デプロイする";
  private static final String ERROR_MESSAGE = "ヘルスチェックがタイムアウトした";
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime FINISHED_AT = LocalDateTime.of(2026, 12, 14, 10, 7);

  @Mock private ExecuteDeployCommandService executeDeployCommandService;
  @Mock private DeployResultQueryService deployResultQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new DeployResultCommandController(
                    executeDeployCommandService, deployResultQueryService))
            .setControllerAdvice(new ReleasePlanExceptionHandler())
            .build();
  }

  /** JSON の文字列値。null ならその項目を本文に含めない。 */
  private static String body(
      @Nullable String actorEmployeeId,
      @Nullable String environment,
      @Nullable String deployVersion,
      @Nullable String rollbackProcedure) {
    StringBuilder json = new StringBuilder("{");
    append(json, "actorEmployeeId", actorEmployeeId);
    append(json, "environment", environment);
    append(json, "deployVersion", deployVersion);
    append(json, "rollbackProcedure", rollbackProcedure);
    return json.append("}").toString();
  }

  private static void append(StringBuilder json, String field, @Nullable String value) {
    if (value == null) {
      return;
    }
    if (json.length() > 1) {
      json.append(",");
    }
    json.append("\"").append(field).append("\":\"").append(value).append("\"");
  }

  private static String validBody() {
    return body("8003", ENVIRONMENT, DEPLOY_VERSION, ROLLBACK_PROCEDURE);
  }

  private MvcResult post(String releasePlanId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/release-plans/" + releasePlanId + "/deploy-results")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private MvcResult post(String body) throws Exception {
    return post(String.valueOf(RELEASE_PLAN_ID.value()), body);
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private static String detail(MvcResult result) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
  }

  /** サービスがデプロイ結果を登録し、登録したデプロイ結果を参照できる状態にする。 */
  private void givenExecuted(DeployResult result) {
    when(executeDeployCommandService.execute(any())).thenReturn(DEPLOY_RESULT_ID);
    when(deployResultQueryService.findById(DEPLOY_RESULT_ID)).thenReturn(Optional.of(result));
  }

  private static DeployResult startedResult(
      String environment, String deployVersion, @Nullable String rollbackProcedure) {
    return DeployResult.start(
        DEPLOY_RESULT_ID,
        RELEASE_PLAN_ID,
        environment,
        deployVersion,
        rollbackProcedure,
        ACTOR_ID,
        STARTED_AT);
  }

  private static DeployResult failedResult() {
    DeployResult result = startedResult(ENVIRONMENT, DEPLOY_VERSION, ROLLBACK_PROCEDURE);
    result.fail(ERROR_MESSAGE, FINISHED_AT);
    return result;
  }

  private ExecuteDeployCommand executedCommand() {
    ArgumentCaptor<ExecuteDeployCommand> captor =
        ArgumentCaptor.forClass(ExecuteDeployCommand.class);
    verify(executeDeployCommandService).execute(captor.capture());
    return captor.getValue();
  }

  @Nested
  @DisplayName("実行できる場合（基本フロー3〜6）")
  class Success {

    @Test
    @DisplayName("実行したとき、201で登録したデプロイ結果を返す（IDは文字列、状態はコード値）")
    void shouldReturnCreatedDeployResult() throws Exception {
      givenExecuted(failedResult());

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      String json = result.getResponse().getContentAsString();
      assertThat(JsonPath.<Object>read(json, "$.id")).isEqualTo("9201");
      assertThat(JsonPath.<Object>read(json, "$.releasePlanId")).isEqualTo("9001");
      assertThat(JsonPath.<Object>read(json, "$.executedBy")).isEqualTo("8003");
      assertThat(JsonPath.<Object>read(json, "$.environment")).isEqualTo(ENVIRONMENT);
      assertThat(JsonPath.<Object>read(json, "$.deployVersion")).isEqualTo(DEPLOY_VERSION);
      assertThat(JsonPath.<Object>read(json, "$.rollbackProcedure")).isEqualTo(ROLLBACK_PROCEDURE);
      assertThat(JsonPath.<Object>read(json, "$.status")).isEqualTo("FAILED");
      assertThat(JsonPath.<Object>read(json, "$.errorMessage")).isEqualTo(ERROR_MESSAGE);
      assertThat(JsonPath.<Object>read(json, "$.startedAt")).isEqualTo("2026-12-14T10:00:00");
      assertThat(JsonPath.<Object>read(json, "$.finishedAt")).isEqualTo("2026-12-14T10:07:00");
    }

    @Test
    @DisplayName("デプロイ中の結果では、終了日時・エラーメッセージはnullで返す")
    void shouldReturnNullFinishedAtWhileDeploying() throws Exception {
      givenExecuted(startedResult(ENVIRONMENT, DEPLOY_VERSION, null));

      MvcResult result = post(validBody());

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      Map<String, Object> json = JsonPath.read(result.getResponse().getContentAsString(), "$");
      assertThat(json.get("status")).isEqualTo("DEPLOYING");
      assertThat(json.get("finishedAt")).isNull();
      assertThat(json.get("errorMessage")).isNull();
      assertThat(json.get("rollbackProcedure")).isNull();
    }

    @Test
    @DisplayName("実行したとき、パスの計画IDと本文の操作者・環境・バージョン・ロールバック手順をコマンドに渡す")
    void shouldPassRequestToCommand() throws Exception {
      givenExecuted(failedResult());

      post(validBody());

      ExecuteDeployCommand command = executedCommand();
      assertThat(command.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(command.actorEmployeeId()).isEqualTo(ACTOR_ID);
      assertThat(command.environment()).isEqualTo(ENVIRONMENT);
      assertThat(command.deployVersion()).isEqualTo(DEPLOY_VERSION);
      assertThat(command.rollbackProcedure()).isEqualTo(ROLLBACK_PROCEDURE);
    }

    @Test
    @DisplayName("ロールバック手順を省略しても201で実行でき、コマンドではnullになる（INF-AD-03 任意）")
    void shouldAcceptMissingRollbackProcedure() throws Exception {
      givenExecuted(startedResult(ENVIRONMENT, DEPLOY_VERSION, null));

      MvcResult result = post(body("8003", ENVIRONMENT, DEPLOY_VERSION, null));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
      assertThat(executedCommand().rollbackProcedure()).isNull();
    }

    @Test
    @DisplayName("空白だけのロールバック手順は入力エラーにしない（未入力として扱う）")
    void shouldNotRejectBlankRollbackProcedure() throws Exception {
      givenExecuted(startedResult(ENVIRONMENT, DEPLOY_VERSION, null));

      MvcResult result = post(body("8003", ENVIRONMENT, DEPLOY_VERSION, "  "));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("環境・バージョン・ロールバック手順が最大文字数ちょうどのとき、201で実行できる（ADR-002）")
    void shouldAcceptMaxLength() throws Exception {
      String environment = "あ".repeat(DeployResult.ENVIRONMENT_MAX_LENGTH);
      String deployVersion = "1".repeat(DeployResult.DEPLOY_VERSION_MAX_LENGTH);
      String rollbackProcedure = "う".repeat(DeployResult.ROLLBACK_PROCEDURE_MAX_LENGTH);
      givenExecuted(startedResult(environment, deployVersion, rollbackProcedure));

      MvcResult result = post(body("8003", environment, deployVersion, rollbackProcedure));

      assertThat(result.getResponse().getStatus()).isEqualTo(201);
    }
  }

  @Nested
  @DisplayName("入力エラー（BUC-AD-03 制約1、最大文字数、数値でないID）は400で、サービスを呼ばない")
  class BadRequest {

    @Test
    @DisplayName("環境を省略・空白にしたとき、400で項目名を返す（環境は必須）")
    void shouldRejectMissingEnvironment() throws Exception {
      MvcResult missing = post(body("8003", null, DEPLOY_VERSION, null));
      MvcResult blank = post(body("8003", "  ", DEPLOY_VERSION, null));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("environment");
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains("environment");
      verifyNoInteractions(executeDeployCommandService);
    }

    @Test
    @DisplayName("バージョンを省略・空白にしたとき、400で項目名を返す（バージョンは必須）")
    void shouldRejectMissingDeployVersion() throws Exception {
      MvcResult missing = post(body("8003", ENVIRONMENT, null, null));
      MvcResult blank = post(body("8003", ENVIRONMENT, " ", null));

      assertProblem(missing, 400);
      assertThat(detail(missing)).contains("deployVersion");
      assertProblem(blank, 400);
      assertThat(detail(blank)).contains("deployVersion");
      verifyNoInteractions(executeDeployCommandService);
    }

    @Test
    @DisplayName("環境・バージョン・ロールバック手順が最大文字数を1文字超えるとき、400で項目名を返す")
    void shouldRejectTooLongFields() throws Exception {
      MvcResult environment =
          post(
              body(
                  "8003",
                  "あ".repeat(DeployResult.ENVIRONMENT_MAX_LENGTH + 1),
                  DEPLOY_VERSION,
                  null));
      MvcResult deployVersion =
          post(
              body(
                  "8003",
                  ENVIRONMENT,
                  "1".repeat(DeployResult.DEPLOY_VERSION_MAX_LENGTH + 1),
                  null));
      MvcResult rollbackProcedure =
          post(
              body(
                  "8003",
                  ENVIRONMENT,
                  DEPLOY_VERSION,
                  "う".repeat(DeployResult.ROLLBACK_PROCEDURE_MAX_LENGTH + 1)));

      assertProblem(environment, 400);
      assertThat(detail(environment)).contains("environment");
      assertProblem(deployVersion, 400);
      assertThat(detail(deployVersion)).contains("deployVersion");
      assertProblem(rollbackProcedure, 400);
      assertThat(detail(rollbackProcedure)).contains("rollbackProcedure");
      verifyNoInteractions(executeDeployCommandService);
    }

    @Test
    @DisplayName("操作者IDを省略したとき、400となる")
    void shouldRejectMissingActor() throws Exception {
      MvcResult result = post(body(null, ENVIRONMENT, DEPLOY_VERSION, null));

      assertProblem(result, 400);
      verifyNoInteractions(executeDeployCommandService);
    }

    @Test
    @DisplayName("計画ID・操作者IDが数値でないとき、400となる")
    void shouldRejectNonNumericIds() throws Exception {
      MvcResult planId = post("abc", validBody());
      MvcResult actorId = post(body("xyz", ENVIRONMENT, DEPLOY_VERSION, null));

      assertProblem(planId, 400);
      assertProblem(actorId, 400);
      verifyNoInteractions(executeDeployCommandService);
    }

    @Test
    @DisplayName("本文がJSONとして読めないとき、400となる")
    void shouldRejectMalformedBody() throws Exception {
      MvcResult result = post("{\"environment\":");

      assertProblem(result, 400);
      verifyNoInteractions(executeDeployCommandService);
    }
  }

  @Nested
  @DisplayName("サービスが拒否した場合の変換（RFC 9457）")
  class ServiceErrors {

    @Test
    @DisplayName("計画が存在しないとき、404となる（前置条件）")
    void shouldReturnNotFound() throws Exception {
      when(executeDeployCommandService.execute(any()))
          .thenThrow(new EntityNotFoundException("Release plan not found: 9001"));

      MvcResult result = post(validBody());

      assertProblem(result, 404);
    }

    @Test
    @DisplayName("操作者が開発者でないとき、403となる（BUC-AD-03 制約2）")
    void shouldReturnForbidden() throws Exception {
      when(executeDeployCommandService.execute(any()))
          .thenThrow(new ReleasePlanPermissionDeniedException("Only a developer can deploy"));

      MvcResult result = post(validBody());

      assertProblem(result, 403);
    }

    @Test
    @DisplayName("ES-04への依頼が失敗したとき、502となり、detailには内部の例外メッセージを含めず再試行を促す（代替フロー4a）")
    void shouldReturnBadGatewayWhenPipelineFails() throws Exception {
      String internalMessage = "ES-04 API connection failed: http://ci-cd.internal:8090";
      when(executeDeployCommandService.execute(any()))
          .thenThrow(new DeployPipelineException(internalMessage));

      MvcResult result = post(validBody());

      assertProblem(result, 502);
      assertThat(detail(result)).isNotBlank().doesNotContain(internalMessage).contains("再試行");
    }

    @Test
    @DisplayName("終端状態のデプロイ結果に対する遷移（IllegalStateException）は409となる")
    void shouldReturnConflictForIllegalState() throws Exception {
      when(executeDeployCommandService.execute(any()))
          .thenThrow(new IllegalStateException("Deploy result cannot change in status SUCCESS"));

      MvcResult result = post(validBody());

      assertProblem(result, 409);
    }
  }
}
