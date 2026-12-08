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
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説作成 API（POST /api/v1/hypotheses、UC-DIS-010、#845）と仮説更新 API（PUT
 * /api/v1/hypotheses/{hypothesisId}、UC-DIS-011、#846）の統合テストです。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("仮説コマンドエンドポイントの統合テスト")
class HypothesisCommandEndpointMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private HypothesisRepository hypothesisRepository;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private CreateHypothesisCommandService createHypothesisCommandService;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;
  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    hypothesisRepository.deleteAll();
    issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("見積もりの手戻りが多い").build());
  }

  @AfterEach
  void tearDown() {
    // 課題を削除する他のテストが FK に阻まれないよう、作成した仮説を片付ける
    hypothesisRepository.deleteAll();
  }

  private Map<String, Object> validBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("issueId", issueId.toString());
    body.put("title", "見積もり前に要求を分割すれば手戻りが減る");
    body.put("hypothesisContent", "要求をINVEST基準で分割してから見積もる");
    body.put("verificationMethod", "2スプリント分の手戻り件数を比較する");
    return body;
  }

  private MvcResult postHypothesis(Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/hypotheses")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("仮説を作成したとき、200で作成内容と状態UNVERIFIEDが返る")
  void shouldCreateHypothesis() throws Exception {
    MvcResult result = postHypothesis(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").isNull()).isFalse();
    assertThat(json.get("issueId").asText()).isEqualTo(issueId.toString());
    assertThat(json.get("title").asText()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
    assertThat(json.get("hypothesisContent").asText()).isEqualTo("要求をINVEST基準で分割してから見積もる");
    assertThat(json.get("verificationMethod").asText()).isEqualTo("2スプリント分の手戻り件数を比較する");
    assertThat(json.get("status").asText()).isEqualTo("UNVERIFIED");
    assertThat(hypothesisRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("仮説名が空のとき、400が返り作成されない")
  void shouldReturnBadRequestWhenTitleIsBlank() throws Exception {
    Map<String, Object> body = validBody();
    body.put("title", "");

    MvcResult result = postHypothesis(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(hypothesisRepository.count()).isZero();
  }

  @Test
  @DisplayName("検証方法が未入力のとき、400が返り作成されない")
  void shouldReturnBadRequestWhenVerificationMethodIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("verificationMethod");

    MvcResult result = postHypothesis(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(hypothesisRepository.count()).isZero();
  }

  @Test
  @DisplayName("関連課題が未指定のとき、400が返る")
  void shouldReturnBadRequestWhenIssueIdIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("issueId");

    MvcResult result = postHypothesis(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("仮説名が200文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenTitleTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("title", "あ".repeat(201));

    MvcResult result = postHypothesis(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("検証方法が200文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenVerificationMethodTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("verificationMethod", "あ".repeat(201));

    MvcResult result = postHypothesis(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("存在しない課題を指定したとき、404がProblem Detailsで返り作成されない")
  void shouldReturnNotFoundWhenIssueDoesNotExist() throws Exception {
    Map<String, Object> body = validBody();
    body.put("issueId", "999999");

    MvcResult result = postHypothesis(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(hypothesisRepository.count()).isZero();
  }

  private SnowflakeId createHypothesis() {
    return createHypothesisCommandService.execute(
        CreateHypothesisCommand.builder()
            .issueId(issueId)
            .title("旧仮説名")
            .hypothesisContent("旧仮説内容")
            .verificationMethod("旧検証方法")
            .build());
  }

  private Map<String, Object> validUpdateBody(String status) {
    Map<String, Object> body = new HashMap<>();
    body.put("title", "見積もり前に要求を分割すれば手戻りが減る");
    body.put("hypothesisContent", "要求をINVEST基準で分割してから見積もる");
    body.put("verificationMethod", "2スプリント分の手戻り件数を比較する");
    body.put("status", status);
    return body;
  }

  private MvcResult putHypothesis(String hypothesisId, Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            put("/api/v1/hypotheses/" + hypothesisId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("仮説を更新したとき、200で更新内容が返り永続化される")
  void shouldUpdateHypothesis() throws Exception {
    SnowflakeId hypothesisId = createHypothesis();

    MvcResult result = putHypothesis(hypothesisId.toString(), validUpdateBody("VERIFYING"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").asText()).isEqualTo(hypothesisId.toString());
    assertThat(json.get("issueId").asText()).isEqualTo(issueId.toString());
    assertThat(json.get("title").asText()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
    assertThat(json.get("status").asText()).isEqualTo("VERIFYING");
    Hypothesis stored = hypothesisRepository.findById(hypothesisId).orElseThrow();
    assertThat(stored.getTitle()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
    assertThat(stored.getHypothesisContent()).isEqualTo("要求をINVEST基準で分割してから見積もる");
    assertThat(stored.getVerificationMethod()).isEqualTo("2スプリント分の手戻り件数を比較する");
    assertThat(stored.getStatus()).isEqualTo(HypothesisStatus.VERIFYING);
    assertThat(stored.getIssueId()).isEqualTo(issueId);
  }

  @Test
  @DisplayName("更新で検証方法が空のとき、400が返り更新されない")
  void shouldReturnBadRequestWhenUpdatingWithBlankVerificationMethod() throws Exception {
    SnowflakeId hypothesisId = createHypothesis();
    Map<String, Object> body = validUpdateBody("VERIFYING");
    body.put("verificationMethod", "");

    MvcResult result = putHypothesis(hypothesisId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(hypothesisRepository.findById(hypothesisId).orElseThrow().getVerificationMethod())
        .isEqualTo("旧検証方法");
  }

  @Test
  @DisplayName("更新で状態が未指定のとき、400が返る")
  void shouldReturnBadRequestWhenUpdatingWithoutStatus() throws Exception {
    SnowflakeId hypothesisId = createHypothesis();
    Map<String, Object> body = validUpdateBody("VERIFYING");
    body.remove("status");

    MvcResult result = putHypothesis(hypothesisId.toString(), body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("存在しない仮説を更新したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenUpdatingMissingHypothesis() throws Exception {
    MvcResult result = putHypothesis("999999", validUpdateBody("VERIFYING"));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("ステートマシン図に無い遷移のとき、409がProblem Detailsで返り更新されない")
  void shouldReturnConflictWhenTransitionIsInvalid() throws Exception {
    SnowflakeId hypothesisId = createHypothesis();

    MvcResult result = putHypothesis(hypothesisId.toString(), validUpdateBody("SUPPORTED"));

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(hypothesisRepository.findById(hypothesisId).orElseThrow().getStatus())
        .isEqualTo(HypothesisStatus.UNVERIFIED);
  }

  @Test
  @DisplayName("支持された仮説を更新したとき、409がProblem Detailsで返る")
  void shouldReturnConflictWhenHypothesisIsSupported() throws Exception {
    SnowflakeId hypothesisId = createHypothesis();
    assertThat(
            putHypothesis(hypothesisId.toString(), validUpdateBody("VERIFYING"))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    assertThat(
            putHypothesis(hypothesisId.toString(), validUpdateBody("SUPPORTED"))
                .getResponse()
                .getStatus())
        .isEqualTo(200);

    MvcResult result = putHypothesis(hypothesisId.toString(), validUpdateBody("SUPPORTED"));

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }
}
