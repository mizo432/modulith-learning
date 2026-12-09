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
import undecided.agiloom.productDiscovery.internal.KanoEvaluationRepository;
import undecided.agiloom.productDiscovery.internal.RequestRepository;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommandService;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano質問票作成 API（POST /api/v1/kano-evaluations、UC-DIS-022）の統合テストです（#857）。 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("Kano質問票作成エンドポイントの統合テスト")
class KanoEvaluationCommandEndpointMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private KanoEvaluationRepository kanoEvaluationRepository;
  @Autowired private RequestRepository requestRepository;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private RegisterRequestCommandService registerRequestCommandService;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;
  private SnowflakeId requestId;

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
  }

  @AfterEach
  void tearDown() {
    // 要望・課題を削除する他のテストが FK に阻まれないよう、作成した Kano評価と要望を片付ける
    kanoEvaluationRepository.deleteAll();
    requestRepository.deleteById(requestId);
  }

  private Map<String, Object> validBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("requestId", requestId.toString());
    body.put("questionId", "Q-001");
    body.put("functionalQuestion", "バックログをCSVで出力できたら、どう感じますか？");
    body.put("nonFunctionalQuestion", "バックログをCSVで出力できなかったら、どう感じますか？");
    return body;
  }

  private MvcResult postKanoQuestionnaire(Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/kano-evaluations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("Kano質問票を作成したとき、200で作成内容が返り回答数と分類は未設定")
  void shouldCreateKanoQuestionnaire() throws Exception {
    MvcResult result = postKanoQuestionnaire(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").isNull()).isFalse();
    assertThat(json.get("requestId").asText()).isEqualTo(requestId.toString());
    assertThat(json.get("questionId").asText()).isEqualTo("Q-001");
    assertThat(json.get("functionalQuestion").asText())
        .isEqualTo("バックログをCSVで出力できたら、どう感じますか？");
    assertThat(json.get("nonFunctionalQuestion").asText())
        .isEqualTo("バックログをCSVで出力できなかったら、どう感じますか？");
    assertThat(json.get("responseCount").isNull()).isTrue();
    assertThat(json.get("classification").isNull()).isTrue();
    assertThat(kanoEvaluationRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("質問IDを省略しても作成できる")
  void shouldCreateWithoutQuestionId() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("questionId");

    MvcResult result = postKanoQuestionnaire(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(kanoEvaluationRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("機能的質問が未入力のとき、400が返り作成されない")
  void shouldReturnBadRequestWhenFunctionalQuestionIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("functionalQuestion");

    MvcResult result = postKanoQuestionnaire(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(kanoEvaluationRepository.count()).isZero();
  }

  @Test
  @DisplayName("非機能的質問が空白のとき、400が返り作成されない")
  void shouldReturnBadRequestWhenNonFunctionalQuestionIsBlank() throws Exception {
    Map<String, Object> body = validBody();
    body.put("nonFunctionalQuestion", " ");

    MvcResult result = postKanoQuestionnaire(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(kanoEvaluationRepository.count()).isZero();
  }

  @Test
  @DisplayName("要望が未指定のとき、400が返る")
  void shouldReturnBadRequestWhenRequestIdIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("requestId");

    MvcResult result = postKanoQuestionnaire(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(kanoEvaluationRepository.count()).isZero();
  }

  @Test
  @DisplayName("質問IDが50文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenQuestionIdTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("questionId", "Q".repeat(KanoEvaluation.QUESTION_ID_MAX_LENGTH + 1));

    MvcResult result = postKanoQuestionnaire(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(kanoEvaluationRepository.count()).isZero();
  }

  @Test
  @DisplayName("存在しない要望を指定したとき、404がProblem Detailsで返り作成されない")
  void shouldReturnNotFoundWhenRequestDoesNotExist() throws Exception {
    Map<String, Object> body = validBody();
    body.put("requestId", "999999");

    MvcResult result = postKanoQuestionnaire(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(kanoEvaluationRepository.count()).isZero();
  }
}
