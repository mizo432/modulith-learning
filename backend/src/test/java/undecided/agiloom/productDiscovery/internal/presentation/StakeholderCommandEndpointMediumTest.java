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
import undecided.agiloom.productDiscovery.internal.StakeholderRepository;

/** ステークホルダー登録 API（POST /api/v1/stakeholders、UC-DIS-014）の統合テストです（#849）。 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("ステークホルダー登録エンドポイントの統合テスト")
class StakeholderCommandEndpointMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private StakeholderRepository stakeholderRepository;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    stakeholderRepository.deleteAll();
  }

  @AfterEach
  void tearDown() {
    stakeholderRepository.deleteAll();
  }

  private Map<String, Object> validBody() {
    Map<String, Object> body = new HashMap<>();
    body.put("name", "田中太郎");
    body.put("organization", "開発部");
    body.put("interest", "プロジェクト進捗");
    body.put("impactScope", "WHOLE");
    body.put("contactMethod", "EMAIL");
    return body;
  }

  private MvcResult postStakeholder(Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/stakeholders")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("ステークホルダーを登録したとき、200で登録内容が返る")
  void shouldRegisterStakeholder() throws Exception {
    MvcResult result = postStakeholder(validBody());

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").isNull()).isFalse();
    assertThat(json.get("name").asText()).isEqualTo("田中太郎");
    assertThat(json.get("organization").asText()).isEqualTo("開発部");
    assertThat(json.get("interest").asText()).isEqualTo("プロジェクト進捗");
    assertThat(json.get("impactScope").asText()).isEqualTo("WHOLE");
    assertThat(json.get("contactMethod").asText()).isEqualTo("EMAIL");
    assertThat(json.get("registeredAt").isNull()).isFalse();
    assertThat(stakeholderRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("任意項目を省略しても登録できる")
  void shouldRegisterStakeholderWithoutOptionalFields() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("organization");
    body.remove("interest");
    body.remove("impactScope");

    MvcResult result = postStakeholder(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(stakeholderRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("名前が空のとき、400が返り登録されない")
  void shouldReturnBadRequestWhenNameIsBlank() throws Exception {
    Map<String, Object> body = validBody();
    body.put("name", "");

    MvcResult result = postStakeholder(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(stakeholderRepository.count()).isZero();
  }

  @Test
  @DisplayName("連絡方法が未入力のとき、400が返り登録されない")
  void shouldReturnBadRequestWhenContactMethodIsMissing() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("contactMethod");

    MvcResult result = postStakeholder(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(stakeholderRepository.count()).isZero();
  }

  @Test
  @DisplayName("名前が100文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenNameTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("name", "あ".repeat(101));

    assertThat(postStakeholder(body).getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("組織が100文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenOrganizationTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("organization", "あ".repeat(101));

    assertThat(postStakeholder(body).getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("関心事が200文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenInterestTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("interest", "あ".repeat(201));

    assertThat(postStakeholder(body).getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("連絡方法が50文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenContactMethodTooLong() throws Exception {
    Map<String, Object> body = validBody();
    body.put("contactMethod", "A".repeat(51));

    assertThat(postStakeholder(body).getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("連絡方法がコード形式でないとき、400がProblem Detailsで返り登録されない")
  void shouldReturnProblemDetailsWhenContactMethodHasInvalidFormat() throws Exception {
    Map<String, Object> body = validBody();
    body.put("contactMethod", "メール");

    MvcResult result = postStakeholder(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
    assertThat(stakeholderRepository.count()).isZero();
  }

  @Test
  @DisplayName("影響範囲がコード形式でないとき、400が返り登録されない")
  void shouldReturnBadRequestWhenImpactScopeHasInvalidFormat() throws Exception {
    Map<String, Object> body = validBody();
    body.put("impactScope", "全体");

    MvcResult result = postStakeholder(body);

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(stakeholderRepository.count()).isZero();
  }
}
