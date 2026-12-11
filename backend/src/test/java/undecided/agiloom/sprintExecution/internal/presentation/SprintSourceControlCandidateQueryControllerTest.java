package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.internal.query.SprintSourceControlCandidateQueryService;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintSourceControlCandidateQueryControllerのテスト（UC-SP-018 関連付け候補の取得）")
class SprintSourceControlCandidateQueryControllerTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(5001L);
  private static final String BASE = "/api/v1/sprints/1001/backlog-items/5001/source-control-candidates";

  @Mock private SprintSourceControlCandidateQueryService candidateQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new SprintSourceControlCandidateQueryController(candidateQueryService))
            .setControllerAdvice(new SprintSourceControlExceptionHandler())
            .build();
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("種別を指定して候補を取得したとき、200でES-03の候補一覧を返す")
  void shouldReturnCandidates() throws Exception {
    when(candidateQueryService.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.PULL_REQUEST))
        .thenReturn(
            List.of(
                new SourceControlCandidate(
                    SourceControlLinkType.PULL_REQUEST,
                    "1075",
                    "UC-SP-018 を実装する",
                    "https://github.com/mizo432/modulith-learning/pull/1075")));

    MvcResult result = get(BASE + "?linkType=PULL_REQUEST");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat((List<?>) JsonPath.read(json, "$.candidates")).hasSize(1);
    assertThat((String) JsonPath.read(json, "$.candidates[0].linkType")).isEqualTo("PULL_REQUEST");
    assertThat((String) JsonPath.read(json, "$.candidates[0].identifier")).isEqualTo("1075");
    assertThat((String) JsonPath.read(json, "$.candidates[0].title")).isEqualTo("UC-SP-018 を実装する");
    assertThat((String) JsonPath.read(json, "$.candidates[0].url"))
        .isEqualTo("https://github.com/mizo432/modulith-learning/pull/1075");
  }

  @Test
  @DisplayName("種別が未指定・区分値に無いとき、400のProblem Detailsとなり候補を取得しない")
  void shouldReturnBadRequestWhenLinkTypeMissingOrUnknown() throws Exception {
    assertProblem(get(BASE), 400);
    assertProblem(get(BASE + "?linkType=TAG"), 400);
    verifyNoInteractions(candidateQueryService);
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(
        get("/api/v1/sprints/abc/backlog-items/5001/source-control-candidates?linkType=COMMIT"),
        400);
    assertProblem(
        get("/api/v1/sprints/1001/backlog-items/abc/source-control-candidates?linkType=COMMIT"),
        400);
    verifyNoInteractions(candidateQueryService);
  }

  @Test
  @DisplayName("スプリントや項目が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(candidateQueryService.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .thenThrow(new EntityNotFoundException("Sprint Backlog item not found: 5001"));

    assertProblem(get(BASE + "?linkType=COMMIT"), 404);
  }

  @Test
  @DisplayName("ES-03と未連携（IllegalStateException）のとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenNotConnected() throws Exception {
    when(candidateQueryService.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .thenThrow(new IllegalStateException("Source control repository setting not found"));

    assertProblem(get(BASE + "?linkType=COMMIT"), 409);
  }

  @Test
  @DisplayName("ES-03への接続に失敗したとき、502のProblem Detailsで再試行を促し、例外の内容は返さない（代替フロー4a）")
  void shouldReturnBadGatewayWhenEs03Fails() throws Exception {
    when(candidateQueryService.fetch(SPRINT_ID, ITEM_ID, SourceControlLinkType.COMMIT))
        .thenThrow(new SourceControlExternalException("GitHub API connection failed"));

    MvcResult result = get(BASE + "?linkType=COMMIT");

    assertProblem(result, 502);
    String detail = JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
    assertThat(detail).contains("再試行");
    assertThat(detail).doesNotContain("GitHub API connection failed");
  }
}
