package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.List;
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
import undecided.agiloom.productDiscovery.internal.KanoEvaluationRepository;
import undecided.agiloom.productDiscovery.internal.RequestRepository;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommandService;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano評価実施 API（POST /api/v1/kano-evaluations/{kanoEvaluationId}/evaluate、UC-DIS-023）の統合テストです（#858）。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("Kano評価実施エンドポイントの統合テスト")
class KanoEvaluationConductEndpointMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private KanoEvaluationRepository kanoEvaluationRepository;
  @Autowired private RequestRepository requestRepository;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private RegisterRequestCommandService registerRequestCommandService;
  @Autowired private CreateKanoQuestionnaireCommandService createKanoQuestionnaireCommandService;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;
  private SnowflakeId requestId;
  private SnowflakeId kanoEvaluationId;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    kanoEvaluationRepository.deleteAll();
    SnowflakeId issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("週次報告の作成に時間がかかる").build());
    requestId =
        registerRequestCommandService.execute(
            RegisterRequestCommand.builder()
                .issueId(issueId)
                .title("バックログをCSVで出力したい")
                .content("週次報告のためにプロダクトバックログを表計算ソフトで加工したい")
                .build());
    kanoEvaluationId =
        createKanoQuestionnaireCommandService.execute(
            CreateKanoQuestionnaireCommand.builder()
                .requestId(requestId)
                .questionId("Q-001")
                .functionalQuestion("バックログをCSVで出力できたら、どう感じますか？")
                .nonFunctionalQuestion("バックログをCSVで出力できなかったら、どう感じますか？")
                .build());
  }

  @AfterEach
  void tearDown() {
    // 要望・課題を削除する他のテストが FK に阻まれないよう、作成した Kano評価と要望を片付ける
    kanoEvaluationRepository.deleteAll();
    requestRepository.deleteById(requestId);
  }

  private static Map<String, Object> response(String functionalAnswer, String nonFunctionalAnswer) {
    Map<String, Object> response = new HashMap<>();
    response.put("functionalAnswer", functionalAnswer);
    response.put("nonFunctionalAnswer", nonFunctionalAnswer);
    return response;
  }

  private Map<String, Object> validBody() {
    Map<String, Object> body = new HashMap<>();
    body.put(
        "responses",
        List.of(
            response("EXPECT", "DISLIKE"),
            response("TOLERATE", "DISLIKE"),
            response("LIKE", "NEUTRAL")));
    return body;
  }

  private MvcResult postEvaluate(String id, Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/kano-evaluations/{kanoEvaluationId}/evaluate", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  private KanoEvaluation reload() {
    return kanoEvaluationRepository.findById(kanoEvaluationId).orElseThrow();
  }

  @Test
  @DisplayName("Kano評価を実施したとき、200で分類と回答数が返り保存される")
  void shouldConductKanoEvaluation() throws Exception {
    MvcResult result = postEvaluate(kanoEvaluationId.toString(), validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").asText()).isEqualTo(kanoEvaluationId.toString());
    assertThat(json.get("requestId").asText()).isEqualTo(requestId.toString());
    assertThat(json.get("classification").asText()).isEqualTo("MUST_BE");
    assertThat(json.get("responseCount").asInt()).isEqualTo(3);
    KanoEvaluation saved = reload();
    assertThat(saved.getClassification()).isEqualTo(KanoClassification.MUST_BE);
    assertThat(saved.getResponseCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("回答が空のとき、400が返り評価されない")
  void shouldReturnBadRequestWhenResponsesAreEmpty() throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("responses", List.of());

    MvcResult result = postEvaluate(kanoEvaluationId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(reload().getClassification()).isNull();
  }

  @Test
  @DisplayName("回答が未指定のとき、400が返り評価されない")
  void shouldReturnBadRequestWhenResponsesAreMissing() throws Exception {
    MvcResult result = postEvaluate(kanoEvaluationId.toString(), new HashMap<>());

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(reload().getClassification()).isNull();
  }

  @Test
  @DisplayName("回答の一方が未入力のとき、400が返り評価されない")
  void shouldReturnBadRequestWhenAnswerIsMissing() throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("responses", List.of(response("EXPECT", null)));

    MvcResult result = postEvaluate(kanoEvaluationId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(reload().getClassification()).isNull();
  }

  @Test
  @DisplayName("所定の選択肢にない回答のとき、400が返り評価されない")
  void shouldReturnBadRequestWhenAnswerIsNotInChoices() throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("responses", List.of(response("LOVE", "DISLIKE")));

    MvcResult result = postEvaluate(kanoEvaluationId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(reload().getClassification()).isNull();
  }

  @Test
  @DisplayName("全回答が矛盾回答のとき、400がProblem Detailsで返り評価されない")
  void shouldReturnBadRequestWhenAllResponsesAreQuestionable() throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("responses", List.of(response("LIKE", "LIKE"), response("DISLIKE", "DISLIKE")));

    MvcResult result = postEvaluate(kanoEvaluationId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(reload().getClassification()).isNull();
  }

  @Test
  @DisplayName("存在しないKano評価を指定したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenKanoEvaluationDoesNotExist() throws Exception {
    MvcResult result = postEvaluate("999999", validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }
}
