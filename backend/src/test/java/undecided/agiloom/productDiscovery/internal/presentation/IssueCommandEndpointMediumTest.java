package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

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

/** 課題登録 API（POST /api/v1/issues、UC-DIS-007）の統合テストです（#842）。 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("課題登録エンドポイントの統合テスト")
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
}
