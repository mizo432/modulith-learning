package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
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
import undecided.agiloom.productDiscovery.internal.IssueRepository;

/**
 * 課題登録 API（POST /api/v1/issues、UC-DIS-007、#842）と課題更新 API（PUT /api/v1/issues/{issueId}、UC-DIS-008、#843）の統合テストです。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("課題コマンドエンドポイントの統合テスト")
class IssueCommandEndpointMediumTest {

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private IssueRepository issueRepository;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    issueRepository.deleteAll();
  }

  private MvcResult postIssue(Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/issues")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  @Test
  @DisplayName("課題を登録したとき、200で登録内容と状態NEWが返る")
  void shouldRegisterIssue() throws Exception {
    MvcResult result =
        postIssue(
            Map.of(
                "title", "見積もりの手戻りが多い",
                "background", "要求の粒度がチームごとに異なる",
                "impact", "スプリント計画が毎回やり直しになる",
                "reporter", "山田 花子"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").isNull()).isFalse();
    assertThat(json.get("title").asText()).isEqualTo("見積もりの手戻りが多い");
    assertThat(json.get("background").asText()).isEqualTo("要求の粒度がチームごとに異なる");
    assertThat(json.get("impact").asText()).isEqualTo("スプリント計画が毎回やり直しになる");
    assertThat(json.get("reporter").asText()).isEqualTo("山田 花子");
    assertThat(json.get("status").asText()).isEqualTo("NEW");
    assertThat(issueRepository.count()).isEqualTo(1L);
  }

  @Test
  @DisplayName("課題名が空のとき、400が返り登録されない")
  void shouldReturnBadRequestWhenTitleIsBlank() throws Exception {
    MvcResult result = postIssue(Map.of("title", ""));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
    assertThat(issueRepository.count()).isZero();
  }

  @Test
  @DisplayName("課題名が200文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenTitleTooLong() throws Exception {
    MvcResult result = postIssue(Map.of("title", "あ".repeat(201)));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("報告者が100文字を超えるとき、400が返る")
  void shouldReturnBadRequestWhenReporterTooLong() throws Exception {
    MvcResult result = postIssue(Map.of("title", "課題", "reporter", "あ".repeat(101)));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  private MvcResult putIssue(String issueId, Map<String, Object> body) throws Exception {
    return mockMvc
        .perform(
            put("/api/v1/issues/" + issueId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
        .andReturn();
  }

  private String registerIssue() throws Exception {
    MvcResult result =
        postIssue(Map.of("title", "見積もりの手戻りが多い", "reporter", "山田 花子"));
    return objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("id").asText();
  }

  @Test
  @DisplayName("課題を更新したとき、200で更新内容が返り報告者は変わらない")
  void shouldUpdateIssue() throws Exception {
    String id = registerIssue();

    MvcResult result =
        putIssue(
            id,
            Map.of(
                "title", "見積もりの手戻りが多い（再定義）",
                "background", "要求の粒度がチームごとに異なる",
                "impact", "スプリント計画が毎回やり直しになる",
                "status", "INVESTIGATING"));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    JsonNode json = objectMapper.readTree(result.getResponse().getContentAsByteArray());
    assertThat(json.get("id").asText()).isEqualTo(id);
    assertThat(json.get("title").asText()).isEqualTo("見積もりの手戻りが多い（再定義）");
    assertThat(json.get("background").asText()).isEqualTo("要求の粒度がチームごとに異なる");
    assertThat(json.get("impact").asText()).isEqualTo("スプリント計画が毎回やり直しになる");
    assertThat(json.get("reporter").asText()).isEqualTo("山田 花子");
    assertThat(json.get("status").asText()).isEqualTo("INVESTIGATING");
  }

  @Test
  @DisplayName("更新で課題名が空のとき、400のProblem Detailsが返る")
  void shouldReturnBadRequestOnUpdateWhenTitleIsBlank() throws Exception {
    String id = registerIssue();

    MvcResult result = putIssue(id, Map.of("title", "", "status", "NEW"));

    assertThat(result.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("存在しない課題を更新したとき、404のProblem Detailsが返る")
  void shouldReturnNotFoundOnUpdateWhenIssueMissing() throws Exception {
    MvcResult result = putIssue("999999", Map.of("title", "課題", "status", "NEW"));

    assertThat(result.getResponse().getStatus()).isEqualTo(404);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }

  @Test
  @DisplayName("新規から解決へ直接更新したとき、409のProblem Detailsが返る")
  void shouldReturnConflictOnIllegalTransition() throws Exception {
    String id = registerIssue();

    MvcResult result = putIssue(id, Map.of("title", "課題", "status", "RESOLVED"));

    assertThat(result.getResponse().getStatus()).isEqualTo(409);
    assertThat(result.getResponse().getContentType()).isEqualTo("application/problem+json");
  }
}
