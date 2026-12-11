package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.io.IOException;
import java.util.Map;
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
import undecided.agiloom.sprintExecution.internal.query.BuildDeployStatus;
import undecided.agiloom.sprintExecution.internal.query.BuildDeployStatusQueryService;
import undecided.agiloom.sprintExecution.internal.query.CiCdPipelineException;
import undecided.agiloom.sprintExecution.spi.PipelineStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("BuildDeployStatusQueryControllerのテスト（UC-SP-019 ビルド・デプロイ状況を確認する、#1076）")
class BuildDeployStatusQueryControllerTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(6001L);
  private static final String PATH = "/api/v1/sprints/1001/backlog-items/6001/build-deploy-status";

  @Mock private BuildDeployStatusQueryService buildDeployStatusQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new BuildDeployStatusQueryController(buildDeployStatusQueryService))
            .setControllerAdvice(new SprintBoardExceptionHandler())
            .build();
  }

  private MvcResult get(String path) throws Exception {
    return mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();
  }

  private static void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  @Test
  @DisplayName("状況を取得したとき、200でIDを文字列、ビルド・デプロイの状況とURLをコード値で返す")
  void shouldReturnBuildAndDeployStatus() throws Exception {
    when(buildDeployStatusQueryService.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .thenReturn(
            new BuildDeployStatus(
                PipelineStatus.SUCCESS,
                "https://ci.example.com/builds/42",
                PipelineStatus.RUNNING,
                "https://ci.example.com/deploys/7"));

    MvcResult result = get(PATH);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
    assertThat(json.read("$.sprintId", Object.class)).isEqualTo("1001");
    assertThat(json.read("$.sprintBacklogItemId", Object.class)).isEqualTo("6001");
    assertThat(json.read("$.buildStatus", String.class)).isEqualTo("SUCCESS");
    assertThat(json.read("$.buildUrl", String.class)).isEqualTo("https://ci.example.com/builds/42");
    assertThat(json.read("$.deployStatus", String.class)).isEqualTo("RUNNING");
    assertThat(json.read("$.deployUrl", String.class))
        .isEqualTo("https://ci.example.com/deploys/7");
  }

  @Test
  @DisplayName("デプロイ状況がないとき、200でデプロイ状況とURLを値なしとして返す")
  void shouldReturnWithoutDeployStatus() throws Exception {
    when(buildDeployStatusQueryService.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .thenReturn(new BuildDeployStatus(PipelineStatus.FAILURE, null, null, null));

    MvcResult result = get(PATH);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    Map<String, Object> body = JsonPath.parse(result.getResponse().getContentAsString()).read("$");
    assertThat(body.get("buildStatus")).isEqualTo("FAILURE");
    assertThat(body.get("buildUrl")).isNull();
    assertThat(body.get("deployStatus")).isNull();
    assertThat(body.get("deployUrl")).isNull();
  }

  @Test
  @DisplayName("スプリントまたは項目が存在しないとき、404の Problem Details を返す")
  void shouldReturn404WhenNotFound() throws Exception {
    when(buildDeployStatusQueryService.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .thenThrow(new EntityNotFoundException("Sprint Backlog item not found: 6001"));

    MvcResult result = get(PATH);

    assertProblem(result, 404);
  }

  @Test
  @DisplayName("ES-04 との連携に失敗したとき、502の Problem Details を返し、内部のメッセージを detail に含めない（代替フロー4a）")
  void shouldReturn502WhenCiCdFails() throws Exception {
    when(buildDeployStatusQueryService.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .thenThrow(
            new CiCdPipelineException("internal-es04-detail: 500 INTERNAL_SERVER_ERROR", new IOException()));

    MvcResult result = get(PATH);

    assertProblem(result, 502);
    DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
    assertThat(json.read("$.status", Integer.class)).isEqualTo(502);
    assertThat(json.read("$.detail", String.class))
        .isNotBlank()
        .doesNotContain("internal-es04-detail");
  }

  @Test
  @DisplayName("スプリントIDが数値でないとき、400の Problem Details を返し、サービスを呼ばない")
  void shouldReturn400WhenSprintIdIsNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/sprints/abc/backlog-items/6001/build-deploy-status");

    assertProblem(result, 400);
    verifyNoInteractions(buildDeployStatusQueryService);
  }

  @Test
  @DisplayName("Sprint Backlog 項目IDが数値でないとき、400の Problem Details を返し、サービスを呼ばない")
  void shouldReturn400WhenItemIdIsNotNumeric() throws Exception {
    MvcResult result = get("/api/v1/sprints/1001/backlog-items/xyz/build-deploy-status");

    assertProblem(result, 400);
    verifyNoInteractions(buildDeployStatusQueryService);
  }
}
