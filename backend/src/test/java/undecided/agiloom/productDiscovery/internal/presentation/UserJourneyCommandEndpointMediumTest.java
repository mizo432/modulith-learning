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
import undecided.agiloom.productDiscovery.internal.UserJourneyRepository;
import undecided.agiloom.productDiscovery.internal.command.CreatePersonaCommand;
import undecided.agiloom.productDiscovery.internal.command.CreatePersonaCommandService;
import undecided.supporting.snowflake.SnowflakeId;

/** ユーザージャーニー作成 API（POST /api/v1/user-journeys、UC-DIS-019）の統合テストです（#854）。 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("ユーザージャーニー作成エンドポイントの統合テスト")
class UserJourneyCommandEndpointMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private UserJourneyRepository userJourneyRepository;
  @Autowired private CreatePersonaCommandService createPersonaCommandService;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;
  private SnowflakeId personaId;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    userJourneyRepository.deleteAll();
    personaId =
        createPersonaCommandService.execute(
            CreatePersonaCommand.builder().name("忙しいPO").userProfile("週次報告を担当するPO").build());
  }

  @AfterEach
  void tearDown() {
    // ペルソナを削除する他のテストが FK に阻まれないよう、作成したユーザージャーニーを片付ける
    userJourneyRepository.deleteAll();
  }

  private Map<String, Object> validBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("personaId", personaId.toString());
    body.put("title", "週次報告を作成する");
    body.put("scene", "金曜日の夕方");
    body.put("action", "バックログを表計算ソフトに転記する");
    body.put("problem", "転記に毎週1時間かかる");
    body.put("emotion", "面倒だと感じる");
    body.put("opportunity", "CSV出力で転記を不要にする");
    return body;
  }

  private MvcResult postUserJourney(Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/user-journeys")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("ユーザージャーニーを作成したとき、200で作成内容が返る")
  void shouldCreateUserJourney() throws Exception {
    MvcResult result = postUserJourney(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").isNull()).isFalse();
    assertThat(json.get("personaId").asText()).isEqualTo(personaId.toString());
    assertThat(json.get("title").asText()).isEqualTo("週次報告を作成する");
    assertThat(json.get("scene").asText()).isEqualTo("金曜日の夕方");
    assertThat(json.get("action").asText()).isEqualTo("バックログを表計算ソフトに転記する");
    assertThat(json.get("problem").asText()).isEqualTo("転記に毎週1時間かかる");
    assertThat(json.get("emotion").asText()).isEqualTo("面倒だと感じる");
    assertThat(json.get("opportunity").asText()).isEqualTo("CSV出力で転記を不要にする");
    assertThat(userJourneyRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("任意項目を省略しても作成できる")
  void shouldCreateUserJourneyWithoutOptionalFields() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("scene");
    body.remove("emotion");
    body.remove("opportunity");

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(userJourneyRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("ジャーニー名が空のとき、400が返り作成されない")
  void shouldReturnBadRequestWhenTitleIsBlank() throws Exception {
    Map<String, Object> body = validBody();
    body.put("title", "");

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(userJourneyRepository.count()).isZero();
  }

  @Test
  @DisplayName("行動が未入力のとき、400が返り作成されない")
  void shouldReturnBadRequestWhenActionIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("action");

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(userJourneyRepository.count()).isZero();
  }

  @Test
  @DisplayName("課題が未入力のとき、400が返り作成されない")
  void shouldReturnBadRequestWhenProblemIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("problem");

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(userJourneyRepository.count()).isZero();
  }

  @Test
  @DisplayName("ペルソナが未指定のとき、400が返る")
  void shouldReturnBadRequestWhenPersonaIdIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("personaId");

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("ジャーニー名が200文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenTitleTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("title", "あ".repeat(201));

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("行動が1000文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenActionTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("action", "あ".repeat(1001));

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("感情が100文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenEmotionTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("emotion", "あ".repeat(101));

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("存在しないペルソナを指定したとき、404がProblem Detailsで返り作成されない")
  void shouldReturnNotFoundWhenPersonaDoesNotExist() throws Exception {
    Map<String, Object> body = validBody();
    body.put("personaId", "999999");

    MvcResult result = postUserJourney(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(userJourneyRepository.count()).isZero();
  }
}
