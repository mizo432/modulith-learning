package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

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
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験計画作成 API（POST /api/v1/experiment-plans、UC-DIS-025、#860）の統合テストです。 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("実験計画コマンドエンドポイントの統合テスト")
class ExperimentPlanCommandEndpointMediumTest {

  private static final String TITLE = "要求分割の効果検証";
  private static final String PLAN_CONTENT = "目的: 手戻り削減の確認。方法: 2スプリントで比較。期間: 4週間";

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private ExperimentPlanRepository experimentPlanRepository;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private CreateHypothesisCommandService createHypothesisCommandService;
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
}
