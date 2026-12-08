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
import undecided.agiloom.productDiscovery.internal.RequestRepository;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.supporting.snowflake.SnowflakeId;

/** 要望登録 API（POST /api/v1/requests、UC-DIS-013）の統合テストです（#848）。 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("要望登録エンドポイントの統合テスト")
class RequestCommandEndpointMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private RequestRepository requestRepository;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;
  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    requestRepository.deleteAll();
    issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("週次報告の作成に時間がかかる").build());
  }

  @AfterEach
  void tearDown() {
    // 課題を削除する他のテストが FK に阻まれないよう、登録した要望を片付ける
    requestRepository.deleteAll();
  }

  private Map<String, Object> validBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("issueId", issueId.toString());
    body.put("title", "バックログをCSVで出力したい");
    body.put("content", "週次報告のためにプロダクトバックログを表計算ソフトで加工したい");
    body.put("submitter", "山田太郎");
    return body;
  }

  private MvcResult postRequest(Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("要望を登録したとき、200で登録内容と状態NEWが返る")
  void shouldRegisterRequest() throws Exception {
    MvcResult result = postRequest(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").isNull()).isFalse();
    assertThat(json.get("issueId").asText()).isEqualTo(issueId.toString());
    assertThat(json.get("title").asText()).isEqualTo("バックログをCSVで出力したい");
    assertThat(json.get("content").asText())
        .isEqualTo("週次報告のためにプロダクトバックログを表計算ソフトで加工したい");
    assertThat(json.get("submitter").asText()).isEqualTo("山田太郎");
    assertThat(json.get("status").asText()).isEqualTo("NEW");
    assertThat(requestRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("提出者を省略しても登録できる")
  void shouldRegisterRequestWithoutSubmitter() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("submitter");

    MvcResult result = postRequest(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(requestRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("要望名が空のとき、400が返り登録されない")
  void shouldReturnBadRequestWhenTitleIsBlank() throws Exception {
    Map<String, Object> body = validBody();
    body.put("title", "");

    MvcResult result = postRequest(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(requestRepository.count()).isZero();
  }

  @Test
  @DisplayName("詳細が未入力のとき、400が返り登録されない")
  void shouldReturnBadRequestWhenContentIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("content");

    MvcResult result = postRequest(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(requestRepository.count()).isZero();
  }

  @Test
  @DisplayName("関連課題が未指定のとき、400が返る")
  void shouldReturnBadRequestWhenIssueIdIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("issueId");

    MvcResult result = postRequest(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("要望名が200文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenTitleTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("title", "あ".repeat(201));

    MvcResult result = postRequest(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("詳細が2000文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenContentTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("content", "あ".repeat(2001));

    MvcResult result = postRequest(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("提出者が100文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenSubmitterTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("submitter", "あ".repeat(101));

    MvcResult result = postRequest(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("存在しない課題を指定したとき、404がProblem Detailsで返り登録されない")
  void shouldReturnNotFoundWhenIssueDoesNotExist() throws Exception {
    Map<String, Object> body = validBody();
    body.put("issueId", "999999");

    MvcResult result = postRequest(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(requestRepository.count()).isZero();
  }
}
