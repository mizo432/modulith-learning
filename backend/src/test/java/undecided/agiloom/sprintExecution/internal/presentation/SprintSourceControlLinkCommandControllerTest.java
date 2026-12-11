package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.internal.command.LinkSprintSourceControlInfoCommand;
import undecided.agiloom.sprintExecution.internal.command.LinkSprintSourceControlInfoCommandService;
import undecided.agiloom.sprintExecution.internal.query.SprintSourceControlLinkQueryService;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintSourceControlLinkCommandControllerのテスト（UC-SP-018 ソース管理情報を関連付ける）")
class SprintSourceControlLinkCommandControllerTest {

  private static final String SHA = "0123456789abcdef0123456789abcdef01234567";
  private static final String VALID_BODY =
      "{\"linkType\":\"COMMIT\",\"identifier\":\"" + SHA + "\",\"actorEmployeeId\":\"8002\"}";

  @Mock private LinkSprintSourceControlInfoCommandService commandService;
  @Mock private SprintSourceControlLinkQueryService linkQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    SprintSourceControlLinkCommandController controller =
        new SprintSourceControlLinkCommandController(commandService, linkQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new SprintSourceControlExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String itemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/"
                        + sprintId
                        + "/backlog-items/"
                        + itemId
                        + "/source-control-links")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private static String body(String linkType, String identifier) {
    return "{\"linkType\":\""
        + linkType
        + "\",\"identifier\":\""
        + identifier
        + "\",\"actorEmployeeId\":\"8002\"}";
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private SprintBacklogItemSourceControlLink link(SnowflakeId id) {
    LocalDateTime now = LocalDateTime.of(2026, 12, 11, 10, 0);
    return SprintBacklogItemSourceControlLink.create(
        id,
        SnowflakeId.of(5001L),
        SourceControlLinkType.COMMIT,
        SHA,
        "feat: ソース管理情報を関連付ける",
        "https://github.com/mizo432/modulith-learning/commit/" + SHA,
        SnowflakeId.of(8002L),
        now,
        now);
  }

  @Test
  @DisplayName("関連付けたとき、200で関連付けた内容を返す（IDは文字列）")
  void shouldLink() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    when(commandService.execute(any())).thenReturn(id);
    when(linkQueryService.findById(id)).thenReturn(Optional.of(link(id)));

    MvcResult result = post("1001", "5001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat((String) JsonPath.read(json, "$.id")).isEqualTo("7001");
    assertThat((String) JsonPath.read(json, "$.sprintBacklogItemId")).isEqualTo("5001");
    assertThat((String) JsonPath.read(json, "$.linkType")).isEqualTo("COMMIT");
    assertThat((String) JsonPath.read(json, "$.identifier")).isEqualTo(SHA);
    assertThat((String) JsonPath.read(json, "$.title")).isEqualTo("feat: ソース管理情報を関連付ける");
    assertThat((String) JsonPath.read(json, "$.url"))
        .isEqualTo("https://github.com/mizo432/modulith-learning/commit/" + SHA);
    assertThat((String) JsonPath.read(json, "$.linkedBy")).isEqualTo("8002");
    ArgumentCaptor<LinkSprintSourceControlInfoCommand> captor =
        ArgumentCaptor.forClass(LinkSprintSourceControlInfoCommand.class);
    verify(commandService).execute(captor.capture());
    LinkSprintSourceControlInfoCommand command = captor.getValue();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getSprintBacklogItemId()).isEqualTo(SnowflakeId.of(5001L));
    assertThat(command.getLinkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(command.getIdentifier()).isEqualTo(SHA);
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("必須項目（種別・識別子・操作者）が未入力のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenRequiredMissing() throws Exception {
    assertProblem(
        post("1001", "5001", "{\"identifier\":\"" + SHA + "\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "5001", "{\"linkType\":\"COMMIT\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "5001", body("COMMIT", "  ")), 400);
    assertProblem(
        post("1001", "5001", "{\"linkType\":\"COMMIT\",\"identifier\":\"" + SHA + "\"}"), 400);
    verifyNoInteractions(commandService);
  }

  @Test
  @DisplayName("種別が区分値に無いとき、400のProblem Detailsとなる")
  void shouldReturnBadRequestWhenLinkTypeUnknown() throws Exception {
    assertProblem(post("1001", "5001", body("TAG", "v1.0.0")), 400);
    verifyNoInteractions(commandService);
  }

  @Test
  @DisplayName("識別子が最大文字数ちょうどのとき、コマンドが実行される")
  void shouldAcceptMaxLengthIdentifier() throws Exception {
    SnowflakeId id = SnowflakeId.of(7001L);
    when(commandService.execute(any())).thenReturn(id);
    when(linkQueryService.findById(id)).thenReturn(Optional.of(link(id)));
    String max = "b".repeat(SprintBacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH);

    MvcResult result = post("1001", "5001", body("BRANCH", max));

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  @DisplayName("識別子が最大文字数を超えるとき、400のProblem Detailsとなる")
  void shouldReturnBadRequestWhenIdentifierTooLong() throws Exception {
    String tooLong = "b".repeat(SprintBacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH + 1);

    assertProblem(post("1001", "5001", body("BRANCH", tooLong)), 400);
    verifyNoInteractions(commandService);
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(post("abc", "5001", VALID_BODY), 400);
    assertProblem(post("1001", "abc", VALID_BODY), 400);
    assertProblem(post("1001", "5001", body("COMMIT", SHA).replace("8002", "abc")), 400);
    verifyNoInteractions(commandService);
  }

  @Test
  @DisplayName("ES-03に無い識別子など入力不正（IllegalArgumentException）のとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIllegalArgument() throws Exception {
    when(commandService.execute(any()))
        .thenThrow(new IllegalArgumentException("Source control info not found in ES-03"));

    assertProblem(post("1001", "5001", VALID_BODY), 400);
  }

  @Test
  @DisplayName("スプリントや項目が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(commandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Backlog item not found: 5001"));

    MvcResult result = post("1001", "5001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("5001");
  }

  @Test
  @DisplayName("重複・ES-03未連携（IllegalStateException）のとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenIllegalState() throws Exception {
    when(commandService.execute(any()))
        .thenThrow(new IllegalStateException("Source control link already exists"));

    assertProblem(post("1001", "5001", VALID_BODY), 409);
  }

  @Test
  @DisplayName("同時の関連付けで一意制約に違反したとき、409のProblem Detailsを返す")
  void shouldReturnConflictWhenUniqueViolated() throws Exception {
    when(commandService.execute(any()))
        .thenThrow(new DataIntegrityViolationException("duplicate key"));

    assertProblem(post("1001", "5001", VALID_BODY), 409);
  }

  @Test
  @DisplayName("ES-03への接続に失敗したとき、502のProblem Detailsで再試行を促し、例外の内容は返さない（代替フロー4a）")
  void shouldReturnBadGatewayWhenEs03Fails() throws Exception {
    when(commandService.execute(any()))
        .thenThrow(
            new SourceControlExternalException("GitHub API error: 401 UNAUTHORIZED token-1075"));

    MvcResult result = post("1001", "5001", VALID_BODY);

    assertProblem(result, 502);
    String detail = JsonPath.read(result.getResponse().getContentAsString(), "$.detail");
    assertThat(detail).contains("再試行");
    assertThat(detail).doesNotContain("GitHub API error").doesNotContain("401").doesNotContain("token");
  }
}
