package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.ExperimentPlanRepository;
import undecided.agiloom.productDiscovery.internal.command.CreateExperimentPlanCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateExperimentPlanCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 実験計画作成 API（POST /api/v1/experiment-plans、UC-DIS-025、#860）と実験結果記録 API（PUT
 * /api/v1/experiment-plans/{experimentPlanId}/result、UC-DIS-026、#861）の統合テストです。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("実験計画コマンドエンドポイントの統合テスト")
class ExperimentPlanCommandEndpointMediumTest {

  private static final String TITLE = "要求分割の効果検証";
  private static final String PLAN_CONTENT = "目的: 手戻り削減の確認。方法: 2スプリントで比較。期間: 4週間";
  private static final String RESULT = "手戻り件数が12件から5件に減った";
  private static final String LEARNING = "見積もり前の分割は手戻り削減に効く";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ExperimentPlanRepository experimentPlanRepository;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private CreateHypothesisCommandService createHypothesisCommandService;
  @Autowired private CreateExperimentPlanCommandService createExperimentPlanCommandService;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;
  private SnowflakeId hypothesisId;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    experimentPlanRepository.deleteAll();
    SnowflakeId issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("見積もりの手戻りが多い").build());
    hypothesisId =
        createHypothesisCommandService.execute(
            CreateHypothesisCommand.builder()
                .issueId(issueId)
                .title("見積もり前に要求を分割すれば手戻りが減る")
                .verificationMethod("2スプリント分の手戻り件数を比較する")
                .build());
  }

  @AfterEach
  void tearDown() {
    // 仮説を削除する他のテストが FK に阻まれないよう、作成した実験計画を片付ける
    experimentPlanRepository.deleteAll();
  }

  private Map<String, Object> validBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("hypothesisId", hypothesisId.toString());
    body.put("title", TITLE);
    body.put("planContent", PLAN_CONTENT);
    return body;
  }

  private MvcResult postExperimentPlan(Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/experiment-plans")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("実験計画を作成したとき、200で作成内容と状態DRAFTが返る")
  void shouldCreateExperimentPlan() throws Exception {
    MvcResult result = postExperimentPlan(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").isNull()).isFalse();
    assertThat(json.get("hypothesisId").asText()).isEqualTo(hypothesisId.toString());
    assertThat(json.get("title").asText()).isEqualTo(TITLE);
    assertThat(json.get("planContent").asText()).isEqualTo(PLAN_CONTENT);
    assertThat(json.get("result").isNull()).isTrue();
    assertThat(json.get("learning").isNull()).isTrue();
    assertThat(json.get("status").asText()).isEqualTo("DRAFT");
    assertThat(experimentPlanRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("実験名が空のとき、400がProblem Detailsで返り作成されない")
  void shouldReturnBadRequestWhenTitleIsBlank() throws Exception {
    Map<String, Object> body = validBody();
    body.put("title", "");

    MvcResult result = postExperimentPlan(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(experimentPlanRepository.count()).isZero();
  }

  @Test
  @DisplayName("計画内容が未入力のとき、400が返り作成されない")
  void shouldReturnBadRequestWhenPlanContentIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("planContent");

    MvcResult result = postExperimentPlan(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(experimentPlanRepository.count()).isZero();
  }

  @Test
  @DisplayName("関連仮説が未指定のとき、400が返る")
  void shouldReturnBadRequestWhenHypothesisIdIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("hypothesisId");

    MvcResult result = postExperimentPlan(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(experimentPlanRepository.count()).isZero();
  }

  @Test
  @DisplayName("実験名が200文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenTitleTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("title", "あ".repeat(ExperimentPlan.TITLE_MAX_LENGTH + 1));

    MvcResult result = postExperimentPlan(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(experimentPlanRepository.count()).isZero();
  }

  @Test
  @DisplayName("存在しない仮説を指定したとき、404がProblem Detailsで返り作成されない")
  void shouldReturnNotFoundWhenHypothesisDoesNotExist() throws Exception {
    Map<String, Object> body = validBody();
    body.put("hypothesisId", "999999");

    MvcResult result = postExperimentPlan(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(experimentPlanRepository.count()).isZero();
  }

  private SnowflakeId createExperimentPlan() {
    return createExperimentPlanCommandService.execute(
        CreateExperimentPlanCommand.builder()
            .hypothesisId(hypothesisId)
            .title(TITLE)
            .planContent(PLAN_CONTENT)
            .build());
  }

  private Map<String, Object> validResultBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("result", RESULT);
    body.put("learning", LEARNING);
    return body;
  }

  private MvcResult putResult(String experimentPlanId, Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            put("/api/v1/experiment-plans/{experimentPlanId}/result", experimentPlanId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("実験結果を記録したとき、200で記録内容と状態COMPLETEDが返り、DBにも保存される")
  void shouldRecordExperimentResult() throws Exception {
    SnowflakeId experimentPlanId = createExperimentPlan();

    MvcResult result = putResult(experimentPlanId.toString(), validResultBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").asText()).isEqualTo(experimentPlanId.toString());
    assertThat(json.get("hypothesisId").asText()).isEqualTo(hypothesisId.toString());
    assertThat(json.get("title").asText()).isEqualTo(TITLE);
    assertThat(json.get("planContent").asText()).isEqualTo(PLAN_CONTENT);
    assertThat(json.get("result").asText()).isEqualTo(RESULT);
    assertThat(json.get("learning").asText()).isEqualTo(LEARNING);
    assertThat(json.get("status").asText()).isEqualTo("COMPLETED");
    ExperimentPlan saved = experimentPlanRepository.findById(experimentPlanId).orElseThrow();
    assertThat(saved.getResult()).isEqualTo(RESULT);
    assertThat(saved.getLearning()).isEqualTo(LEARNING);
    assertThat(saved.getStatus()).isEqualTo(ExperimentPlanStatus.COMPLETED);
  }

  @Test
  @DisplayName("実施結果が空白のみのとき、400がProblem Detailsで返り記録されない")
  void shouldReturnBadRequestWhenResultIsBlank() throws Exception {
    SnowflakeId experimentPlanId = createExperimentPlan();
    Map<String, Object> body = validResultBody();
    body.put("result", "   ");

    MvcResult result = putResult(experimentPlanId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    ExperimentPlan saved = experimentPlanRepository.findById(experimentPlanId).orElseThrow();
    assertThat(saved.getResult()).isNull();
    assertThat(saved.getStatus()).isEqualTo(ExperimentPlanStatus.DRAFT);
  }

  @Test
  @DisplayName("実施結果が未指定のとき、400が返り記録されない")
  void shouldReturnBadRequestWhenResultIsMissing() throws Exception {
    SnowflakeId experimentPlanId = createExperimentPlan();
    Map<String, Object> body = validResultBody();
    body.remove("result");

    MvcResult result = putResult(experimentPlanId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    ExperimentPlan saved = experimentPlanRepository.findById(experimentPlanId).orElseThrow();
    assertThat(saved.getResult()).isNull();
    assertThat(saved.getStatus()).isEqualTo(ExperimentPlanStatus.DRAFT);
  }

  @Test
  @DisplayName("学びが未指定のとき、200で学びはnullとして記録される")
  void shouldRecordWithoutLearning() throws Exception {
    SnowflakeId experimentPlanId = createExperimentPlan();
    Map<String, Object> body = validResultBody();
    body.remove("learning");

    MvcResult result = putResult(experimentPlanId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("learning").isNull()).isTrue();
    assertThat(json.get("status").asText()).isEqualTo("COMPLETED");
  }

  @Test
  @DisplayName("実施結果が2000文字を超えても、200で記録される（TEXT）")
  void shouldRecordLongResult() throws Exception {
    SnowflakeId experimentPlanId = createExperimentPlan();
    Map<String, Object> body = validResultBody();
    body.put("result", "あ".repeat(2001));
    body.put("learning", "い".repeat(2001));

    MvcResult result = putResult(experimentPlanId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    ExperimentPlan saved = experimentPlanRepository.findById(experimentPlanId).orElseThrow();
    assertThat(saved.getResult()).hasSize(2001);
    assertThat(saved.getLearning()).hasSize(2001);
  }

  @Test
  @DisplayName("存在しない実験計画に記録したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenExperimentPlanDoesNotExist() throws Exception {
    MvcResult result = putResult("999999", validResultBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("実験計画IDが数値でないとき、400がProblem Detailsで返る")
  void shouldReturnBadRequestWhenExperimentPlanIdIsNotNumeric() throws Exception {
    MvcResult result = putResult("not-a-number", validResultBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("完了した実験計画に再記録したとき、409がProblem Detailsで返り記録済みの値は変わらない")
  void shouldReturnConflictWhenRecordingTwice() throws Exception {
    SnowflakeId experimentPlanId = createExperimentPlan();
    assertThat(putResult(experimentPlanId.toString(), validResultBody()).getResponse().getStatus())
        .isEqualTo(200);
    Map<String, Object> body = validResultBody();
    body.put("result", "上書きの結果");
    body.put("learning", "上書きの学び");

    MvcResult result = putResult(experimentPlanId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    ExperimentPlan saved = experimentPlanRepository.findById(experimentPlanId).orElseThrow();
    assertThat(saved.getResult()).isEqualTo(RESULT);
    assertThat(saved.getLearning()).isEqualTo(LEARNING);
  }
}
